package com.gorkys.ppocrv5;

import android.content.Context;
import android.graphics.Bitmap;

import ai.onnxruntime.OnnxTensor;
import ai.onnxruntime.OrtEnvironment;
import ai.onnxruntime.OrtException;
import ai.onnxruntime.OrtSession;

import java.nio.FloatBuffer;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Map;

final class OnnxOcrEngine implements OcrEngine {
    private final Context context;
    private final OcrConfig config;

    private OrtEnvironment environment;
    private OrtSession detSession;
    private OrtSession recSession;
    private OrtSession clsSession;
    private String detInputName;
    private String recInputName;
    private String clsInputName;
    private CtcLabelDecoder decoder;
    private boolean ready;

    OnnxOcrEngine(Context context, OcrConfig config) {
        this.context = context.getApplicationContext();
        this.config = config;
    }

    @Override
    public void init() throws Exception {
        ModelLocator.ResolvedModels models = ModelLocator.resolve(context, config);
        environment = OrtEnvironment.getEnvironment();
        detSession = createSession(models.detModel);
        recSession = createSession(models.recModel);
        if (config.enableClassifier && models.clsModel != null) {
            clsSession = createSession(models.clsModel);
        }
        detInputName = detSession.getInputNames().iterator().next();
        recInputName = recSession.getInputNames().iterator().next();
        clsInputName = clsSession == null ? null : clsSession.getInputNames().iterator().next();
        decoder = new CtcLabelDecoder(models.labels);
        ready = true;
    }

    private OrtSession createSession(byte[] modelBytes) throws OrtException {
        OrtSession.SessionOptions options = new OrtSession.SessionOptions();
        options.setIntraOpNumThreads(config.parallelThreads);
        options.setInterOpNumThreads(1);
        options.setOptimizationLevel(OrtSession.SessionOptions.OptLevel.ALL_OPT);
        return environment.createSession(modelBytes, options);
    }

    @Override
    public boolean isReady() {
        return ready;
    }

    @Override
    public String getBackendName() {
        return "onnxruntime";
    }

    @Override
    public float getDefaultMinConfidence() {
        return config.recScoreThresh;
    }

    @Override
    public List<OcrResultItem> detect(Bitmap bitmap, DetectRequest request) throws Exception {
        ensureReady();
        int maxSideLen = request.maxSideLen > 0 ? request.maxSideLen : config.detLimitSideLen;
        DetPreprocessor.Result detInput = DetPreprocessor.prepare(bitmap, maxSideLen);
        float[][] scoreMap;
        try (OnnxTensor tensor = OnnxTensor.createTensor(environment, FloatBuffer.wrap(detInput.tensor), detInput.shape);
             OrtSession.Result result = detSession.run(Collections.singletonMap(detInputName, tensor))) {
            scoreMap = extractDetMap(result.get(0).getValue());
        }
        List<DbPostProcessor.BoxInfo> boxes = DbPostProcessor.process(
                scoreMap,
                detInput.resizedWidth,
                detInput.resizedHeight,
                detInput.originalWidth,
                detInput.originalHeight,
                request.boxThresh,
                request.boxScoreThresh,
                request.unClipRatio
        );

        List<OcrResultItem> output = new ArrayList<>();
        float scoreThreshold = Math.max(request.confidence, config.recScoreThresh);
        for (DbPostProcessor.BoxInfo box : boxes) {
            Bitmap crop = BitmapImageUtils.cropByBox(bitmap, box.box);
            if (crop.getWidth() < 2 || crop.getHeight() < 2) {
                crop.recycle();
                continue;
            }
            try {
                RotationResult rotation = request.doCls ? maybeRotateByClassifier(crop) : new RotationResult(crop, 0f, 0f);
                try {
                    CtcLabelDecoder.DecodeResult decodeResult = recognize(rotation.bitmap);
                    if (decodeResult.text.isEmpty() || decodeResult.score < scoreThreshold) {
                        continue;
                    }
                    output.add(new OcrResultItem(
                            decodeResult.text,
                            decodeResult.score,
                            box.box,
                            box.angle,
                            box.score,
                            rotation.label,
                            rotation.confidence
                    ));
                } finally {
                    if (rotation.bitmap != crop && !rotation.bitmap.isRecycled()) {
                        rotation.bitmap.recycle();
                    }
                }
            } finally {
                if (!crop.isRecycled()) {
                    crop.recycle();
                }
            }
        }
        GeometryUtils.sortReadingOrder(output);
        return output;
    }

    private RotationResult maybeRotateByClassifier(Bitmap crop) throws Exception {
        if (clsSession == null) {
            return new RotationResult(crop, 0f, 0f);
        }
        PpocrTensorizer.TensorInput tensorInput = ClsTensorizer.prepare(crop, config.clsImageHeight, config.clsImageWidth);
        float[][] logits;
        try (OnnxTensor tensor = OnnxTensor.createTensor(environment, FloatBuffer.wrap(tensorInput.tensor), tensorInput.shape);
             OrtSession.Result result = clsSession.run(Collections.singletonMap(clsInputName, tensor))) {
            logits = extractClsLogits(result.get(0).getValue());
        }
        if (logits.length == 0 || logits[0].length < 2) {
            return new RotationResult(crop, 0f, 0f);
        }
        float[] scores = softmax(logits[0]);
        if (scores[1] > scores[0] && scores[1] >= config.clsThresh) {
            return new RotationResult(BitmapImageUtils.rotate180(crop), 180f, scores[1]);
        }
        return new RotationResult(crop, 0f, scores[0]);
    }

    private CtcLabelDecoder.DecodeResult recognize(Bitmap crop) throws Exception {
        PpocrTensorizer.TensorInput tensorInput = PpocrTensorizer.prepare(crop, config.recImageHeight, config.recImageWidth);
        float[][] logits;
        try (OnnxTensor tensor = OnnxTensor.createTensor(environment, FloatBuffer.wrap(tensorInput.tensor), tensorInput.shape);
             OrtSession.Result result = recSession.run(Collections.singletonMap(recInputName, tensor))) {
            logits = extractRecLogits(result.get(0).getValue());
        }
        return decoder.decode(logits);
    }

    private void ensureReady() {
        if (!ready || detSession == null || recSession == null) {
            throw new IllegalStateException("OCR engine is not initialized");
        }
    }

    private float[][] extractDetMap(Object value) {
        if (value instanceof float[][][][]) {
            return ((float[][][][]) value)[0][0];
        }
        if (value instanceof float[][][]) {
            return ((float[][][]) value)[0];
        }
        throw new IllegalStateException("unexpected det output type: " + value.getClass().getName());
    }

    private float[][] extractClsLogits(Object value) {
        if (value instanceof float[][]) {
            return (float[][]) value;
        }
        throw new IllegalStateException("unexpected cls output type: " + value.getClass().getName());
    }

    private float[][] extractRecLogits(Object value) {
        if (value instanceof float[][][]) {
            return ((float[][][]) value)[0];
        }
        throw new IllegalStateException("unexpected rec output type: " + value.getClass().getName());
    }

    private float[] softmax(float[] logits) {
        float max = Float.NEGATIVE_INFINITY;
        for (float logit : logits) {
            max = Math.max(max, logit);
        }
        double sum = 0d;
        float[] output = new float[logits.length];
        for (int i = 0; i < logits.length; i++) {
            output[i] = (float) Math.exp(logits[i] - max);
            sum += output[i];
        }
        if (sum == 0d) {
            return output;
        }
        for (int i = 0; i < output.length; i++) {
            output[i] = (float) (output[i] / sum);
        }
        return output;
    }

    private static final class RotationResult {
        final Bitmap bitmap;
        final float label;
        final float confidence;

        private RotationResult(Bitmap bitmap, float label, float confidence) {
            this.bitmap = bitmap;
            this.label = label;
            this.confidence = confidence;
        }
    }

    @Override
    public void close() throws Exception {
        ready = false;
        closeQuietly(clsSession);
        closeQuietly(recSession);
        closeQuietly(detSession);
        clsSession = null;
        recSession = null;
        detSession = null;
    }

    private void closeQuietly(AutoCloseable closeable) throws Exception {
        if (closeable != null) {
            closeable.close();
        }
    }
}

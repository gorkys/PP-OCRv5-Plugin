package com.gorkys.ppocrv5;

import android.content.Context;
import android.graphics.Bitmap;

import org.autojs.plugin.sdk.Plugin;

import java.util.List;

public class PpOcrV5Plugin extends Plugin {
    public PpOcrV5Plugin(Context context, Context selfContext, Object runtime, Object topLevelScope) {
        super(context, selfContext, runtime, topLevelScope);
    }

    @Override
    public String getAssetsScriptDir() {
        return "ppocrv5";
    }

    public PaddleOcrInstance create() {
        return new PaddleOcrInstance(getSelfContext());
    }

    public String getPluginVersion() {
        return BuildConfig.VERSION_NAME;
    }

    public static final class PaddleOcrInstance {
        private final Context context;
        private OcrEngine engine;
        private String modelPath = OcrConfig.DEFAULT_MODELS;
        private String modelName = OcrConfig.DEFAULT_MODEL_NAME;
        private String keysName = OcrConfig.DEFAULT_LABELS_FILE;
        private boolean classifierEnabled;

        public PaddleOcrInstance(Context context) {
            this.context = context.getApplicationContext();
        }

        public synchronized boolean init(String modelPath, String modelName, String keysName) {
            try {
                updateConfig(modelPath, modelName, keysName);
                initializeEngine(true);
                return true;
            } catch (Exception e) {
                throw new IllegalStateException("failed to init OCR engine: " + e.getMessage(), e);
            }
        }

        public synchronized List<CompatOcrResult> detect(
                Bitmap bitmap,
                int[] region,
                boolean scaleUp,
                int maxSideLen,
                int padding,
                double boxScoreThresh,
                double boxThresh,
                double unClipRatio,
                boolean doCls,
                boolean mostCls) {
            if (bitmap == null) {
                throw new IllegalArgumentException("bitmap is required");
            }
            try {
                ensureEngine(doCls);
                DetectRequest request = DetectRequest.fromPluginArgs(
                        bitmap,
                        region,
                        scaleUp,
                        maxSideLen,
                        padding,
                        (float) boxScoreThresh,
                        (float) boxThresh,
                        (float) unClipRatio,
                        doCls,
                        mostCls,
                        engine.getDefaultMinConfidence()
                );
                try (BitmapImageUtils.PreparedBitmap preparedBitmap = BitmapImageUtils.prepare(bitmap, request)) {
                    List<OcrResultItem> result = engine.detect(preparedBitmap.bitmap, request);
                    return CompatOcrResult.from(result, preparedBitmap.offsetX, preparedBitmap.offsetY, preparedBitmap.scale);
                }
            } catch (Exception e) {
                throw new IllegalStateException("ocr detect failed: " + e.getMessage(), e);
            }
        }

        public synchronized void release() {
            if (engine == null) {
                return;
            }
            try {
                engine.close();
            } catch (Exception e) {
                throw new IllegalStateException("failed to release OCR engine: " + e.getMessage(), e);
            } finally {
                engine = null;
                classifierEnabled = false;
            }
        }

        public synchronized boolean isReady() {
            return engine != null && engine.isReady();
        }

        private void updateConfig(String modelPath, String modelName, String keysName) {
            this.modelPath = modelPath == null || modelPath.trim().isEmpty() ? OcrConfig.DEFAULT_MODELS : modelPath.trim();
            this.modelName = modelName == null || modelName.trim().isEmpty() ? OcrConfig.DEFAULT_MODEL_NAME : modelName.trim();
            this.keysName = keysName == null || keysName.trim().isEmpty() ? OcrConfig.DEFAULT_LABELS_FILE : keysName.trim();
        }

        private void ensureEngine(boolean requireClassifier) throws Exception {
            if (engine != null && engine.isReady() && (!requireClassifier || classifierEnabled)) {
                return;
            }
            initializeEngine(requireClassifier);
        }

        private void initializeEngine(boolean enableClassifier) throws Exception {
            closeEngineQuietly();
            OcrConfig config = OcrConfig.forPlugin(modelPath, modelName, keysName, enableClassifier);
            OcrEngine nextEngine = new OnnxOcrEngine(context, config);
            nextEngine.init();
            engine = nextEngine;
            classifierEnabled = enableClassifier;
        }

        private void closeEngineQuietly() throws Exception {
            if (engine == null) {
                return;
            }
            try {
                engine.close();
            } finally {
                engine = null;
                classifierEnabled = false;
            }
        }
    }
}

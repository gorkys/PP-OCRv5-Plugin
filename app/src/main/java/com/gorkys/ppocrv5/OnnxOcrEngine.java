package com.gorkys.ppocrv5;

import android.content.Context;
import android.graphics.Bitmap;
import android.os.SystemClock;
import android.util.Log;

import ai.onnxruntime.OnnxTensor;
import ai.onnxruntime.OrtEnvironment;
import ai.onnxruntime.OrtException;
import ai.onnxruntime.OrtProvider;
import ai.onnxruntime.OrtSession;

import java.nio.FloatBuffer;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.Callable;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;

final class OnnxOcrEngine implements OcrEngine {
    private static final String TAG = "PP-OCRv5";
    private static final int MAX_CLS_BATCH_SIZE = 8;
    private static final int MAX_REC_BATCH_SIZE = 16;
    private static final int REC_BATCH_WIDTH_BUDGET = 4096;
    private static final int MOST_CLS_MIN_TASKS = 12;
    private static final int MOST_CLS_MIN_SAMPLES = 4;
    private static final int MOST_CLS_MAX_SAMPLES = 8;
    private static final float MOST_CLS_DOMINANT_RATIO = 0.75f;

    private final Context context;
    private final OcrConfig config;
    private final FloatBufferPool detTensorPool = new FloatBufferPool();
    private final FloatBufferPool recTensorPool = new FloatBufferPool();
    private final FloatBufferPool clsTensorPool = new FloatBufferPool();

    private OrtEnvironment environment;
    private OrtSession detSession;
    private OrtSession recSession;
    private OrtSession recParallelSession;
    private OrtSession clsSession;
    private String detInputName;
    private String recInputName;
    private String recParallelInputName;
    private String clsInputName;
    private CtcLabelDecoder decoder;
    private ModelLocator.ResolvedModels resolvedModels;
    private Set<OrtProvider> availableProviders;
    private ExecutorService recExecutor;
    private boolean ready;

    OnnxOcrEngine(Context context, OcrConfig config) {
        this.context = context.getApplicationContext();
        this.config = config;
    }

    @Override
    public void init() throws Exception {
        long startedAt = now();
        resolvedModels = ModelLocator.resolve(context, config);
        long resolveCost = now() - startedAt;

        environment = OrtEnvironment.getEnvironment();
        availableProviders = OrtEnvironment.getAvailableProviders();
        long sessionStartedAt = now();
        detSession = createSession("det", resolvedModels.detModelPath, resolvedModels.detModelBytes, false);
        recSession = createSession("rec", resolvedModels.recModelPath, resolvedModels.recModelBytes, false, recThreadCount());
        detInputName = detSession.getInputNames().iterator().next();
        recInputName = recSession.getInputNames().iterator().next();
        initParallelRecSessionIfNeeded();
        decoder = new CtcLabelDecoder(resolvedModels.labels);
        if (config.enableClassifier) {
            ensureClassifierReady();
        }
        ready = true;

        Log.d(TAG, "engine ready: resolve=" + formatMillis(resolveCost) + "ms, sessions="
                + formatMillis(now() - sessionStartedAt) + "ms, classifier=" + (clsSession != null));
    }

    @Override
    public void ensureClassifierReady() throws Exception {
        if (clsSession != null || resolvedModels == null
                || (resolvedModels.clsModelPath == null && resolvedModels.clsModelBytes == null)) {
            return;
        }
        long startedAt = now();
        clsSession = createSession("cls", resolvedModels.clsModelPath, resolvedModels.clsModelBytes, true);
        clsInputName = clsSession.getInputNames().iterator().next();
        Log.d(TAG, "classifier session loaded in " + formatMillis(now() - startedAt) + "ms");
    }

    private OrtSession createSession(String sessionName, String modelPath, byte[] modelBytes, boolean preferXnnpack) throws OrtException {
        return createSession(sessionName, modelPath, modelBytes, preferXnnpack, config.parallelThreads);
    }

    private OrtSession createSession(
            String sessionName,
            String modelPath,
            byte[] modelBytes,
            boolean preferXnnpack,
            int intraOpThreads) throws OrtException {
        OrtSession.SessionOptions options = new OrtSession.SessionOptions();
        options.setIntraOpNumThreads(Math.max(1, intraOpThreads));
        options.setInterOpNumThreads(1);
        options.setOptimizationLevel(OrtSession.SessionOptions.OptLevel.ALL_OPT);
        boolean useXnnpack = preferXnnpack && tryEnableXnnpack(options, sessionName);
        if (modelPath != null && !modelPath.trim().isEmpty()) {
            Log.d(TAG, "session " + sessionName + " source=path, provider=" + (useXnnpack ? "xnnpack" : "cpu"));
            return environment.createSession(modelPath, options);
        }
        if (modelBytes != null && modelBytes.length > 0) {
            Log.d(TAG, "session " + sessionName + " source=memory, provider=" + (useXnnpack ? "xnnpack" : "cpu"));
            return environment.createSession(modelBytes, options);
        }
        throw new IllegalStateException("model source is missing");
    }

    private void initParallelRecSessionIfNeeded() throws OrtException {
        if (!shouldUseParallelRec()) {
            return;
        }
        try {
            recParallelSession = createSession(
                    "rec-aux",
                    resolvedModels.recModelPath,
                    resolvedModels.recModelBytes,
                    false,
                    recThreadCount()
            );
            recParallelInputName = recParallelSession.getInputNames().iterator().next();
            recExecutor = Executors.newFixedThreadPool(2);
            Log.d(TAG, "parallel rec enabled, workerThreads=" + recThreadCount());
        } catch (Exception e) {
            closeQuietlyNoThrow(recParallelSession);
            recParallelSession = null;
            recParallelInputName = null;
            if (recExecutor != null) {
                recExecutor.shutdownNow();
                recExecutor = null;
            }
            Log.w(TAG, "failed to init parallel rec session, fallback to single session: " + e.getMessage());
        }
    }

    private boolean shouldUseParallelRec() {
        return Runtime.getRuntime().availableProcessors() >= 4;
    }

    private int recThreadCount() {
        if (!shouldUseParallelRec()) {
            return config.parallelThreads;
        }
        return Math.max(1, config.parallelThreads / 2);
    }

    private boolean tryEnableXnnpack(OrtSession.SessionOptions options, String sessionName) {
        if (availableProviders == null || !availableProviders.contains(OrtProvider.XNNPACK)) {
            return false;
        }
        try {
            Map<String, String> providerOptions = new LinkedHashMap<>();
            providerOptions.put("intra_op_num_threads", String.valueOf(Math.max(1, config.parallelThreads)));
            options.addXnnpack(providerOptions);
            return true;
        } catch (Exception e) {
            Log.w(TAG, "session " + sessionName + " failed to enable XNNPACK, fallback to CPU: " + e.getMessage());
            return false;
        }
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
        long totalStartedAt = now();
        int maxSideLen = request.maxSideLen > 0 ? request.maxSideLen : config.detLimitSideLen;

        long detPrepStartedAt = now();
        DetPreprocessor.Result detInput = DetPreprocessor.prepare(bitmap, maxSideLen, detTensorPool);
        long detPrepCost = now() - detPrepStartedAt;

        float[][] scoreMap;
        long detRunStartedAt = now();
        try (OnnxTensor tensor = OnnxTensor.createTensor(environment, detInput.tensor, detInput.shape);
             OrtSession.Result result = detSession.run(Collections.singletonMap(detInputName, tensor))) {
            scoreMap = extractDetMap(result.get(0).getValue());
        }
        long detRunCost = now() - detRunStartedAt;

        long postStartedAt = now();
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
        long postCost = now() - postStartedAt;

        CropCollection cropCollection = collectCrops(bitmap, boxes);

        ClassifyMetrics classifyMetrics = ClassifyMetrics.disabled();
        if (request.doCls && !cropCollection.tasks.isEmpty()) {
            classifyMetrics = classifyTasks(cropCollection.tasks, request.mostCls);
        }

        RecognizeMetrics recognizeMetrics;
        float scoreThreshold = Math.max(request.confidence, config.recScoreThresh);
        long recognizeStartedAt = now();
        try {
            recognizeMetrics = recognizeTasks(cropCollection.tasks, scoreThreshold);
        } finally {
            recycleTasks(cropCollection.tasks);
        }
        long recWallCost = now() - recognizeStartedAt;

        long sortStartedAt = now();
        GeometryUtils.sortReadingOrder(recognizeMetrics.output);
        long sortCost = now() - sortStartedAt;

        logDetect(
                request,
                boxes.size(),
                cropCollection.tasks.size(),
                recognizeMetrics.output.size(),
                detPrepCost,
                detRunCost,
                postCost,
                cropCollection.cropCostNanos,
                classifyMetrics,
                recWallCost,
                recognizeMetrics.prepareCostNanos,
                recognizeMetrics.runCostNanos,
                recognizeMetrics.parallel,
                sortCost,
                now() - totalStartedAt
        );
        return recognizeMetrics.output;
    }

    private CropCollection collectCrops(Bitmap bitmap, List<DbPostProcessor.BoxInfo> boxes) {
        List<CropTask> tasks = new ArrayList<>(boxes.size());
        long cropCost = 0L;
        for (DbPostProcessor.BoxInfo box : boxes) {
            long startedAt = now();
            Bitmap crop = BitmapImageUtils.cropByBox(bitmap, box.box);
            cropCost += now() - startedAt;
            if (crop.getWidth() < 2 || crop.getHeight() < 2) {
                crop.recycle();
                continue;
            }
            int recognitionWidth = PpocrTensorizer.computeInputWidth(crop, config.recImageHeight, config.recImageWidth);
            tasks.add(new CropTask(box, crop, recognitionWidth));
        }
        return new CropCollection(tasks, cropCost);
    }

    private ClassifyMetrics classifyTasks(List<CropTask> tasks, boolean mostCls) throws Exception {
        if (clsSession == null) {
            return ClassifyMetrics.disabled();
        }
        if (!mostCls || tasks.size() < MOST_CLS_MIN_TASKS) {
            return classifyTasksFull(tasks);
        }

        List<CropTask> sampledTasks = selectMostClsSamples(tasks);
        ClassifyMetrics sampledMetrics = classifyTasksFull(sampledTasks, "most", sampledTasks.size());
        MajorityVote vote = evaluateMajorityVote(sampledTasks);
        if (!vote.strongConsensus) {
            ClassifyMetrics fallbackMetrics = classifyTasksFull(tasks);
            return sampledMetrics.merge(fallbackMetrics, "most-fallback", sampledTasks.size());
        }

        applyMajorityRotation(tasks, vote);
        return sampledMetrics.withMode("most", sampledTasks.size());
    }

    private ClassifyMetrics classifyTasksFull(List<CropTask> tasks) throws Exception {
        return classifyTasksFull(tasks, "full", tasks.size());
    }

    private ClassifyMetrics classifyTasksFull(List<CropTask> tasks, String mode, int sampledCount) throws Exception {
        long prepareCost = 0L;
        long runCost = 0L;
        int sampleSize = 3 * config.clsImageHeight * config.clsImageWidth;
        for (int start = 0; start < tasks.size(); start += MAX_CLS_BATCH_SIZE) {
            int batchSize = Math.min(MAX_CLS_BATCH_SIZE, tasks.size() - start);
            int floatCount = batchSize * sampleSize;
            FloatBuffer tensorBuffer = clsTensorPool.acquire(floatCount);
            zeroBuffer(tensorBuffer, floatCount);

            long prepareStartedAt = now();
            for (int i = 0; i < batchSize; i++) {
                ClsTensorizer.write(
                        tasks.get(start + i).crop,
                        config.clsImageHeight,
                        config.clsImageWidth,
                        tensorBuffer,
                        i * sampleSize
                );
            }
            prepareCost += now() - prepareStartedAt;
            tensorBuffer.position(0);

            float[][] logits;
            long runStartedAt = now();
            try (OnnxTensor tensor = OnnxTensor.createTensor(
                    environment,
                    tensorBuffer,
                    new long[]{batchSize, 3, config.clsImageHeight, config.clsImageWidth}
            );
                 OrtSession.Result result = clsSession.run(Collections.singletonMap(clsInputName, tensor))) {
                logits = extractClsLogits(result.get(0).getValue());
            }
            runCost += now() - runStartedAt;

            for (int i = 0; i < batchSize; i++) {
                CropTask task = tasks.get(start + i);
                if (logits.length <= i || logits[i].length < 2) {
                    task.setRotation(task.crop, 0f, 0f);
                    continue;
                }
                float[] scores = softmax(logits[i]);
                if (scores[1] > scores[0] && scores[1] >= config.clsThresh) {
                    task.setRotation(BitmapImageUtils.rotate180(task.crop), 180f, scores[1]);
                } else {
                    task.setRotation(task.crop, 0f, scores[0]);
                }
            }
        }
        return new ClassifyMetrics(prepareCost, runCost, mode, sampledCount);
    }

    private List<CropTask> selectMostClsSamples(List<CropTask> tasks) {
        List<CropTask> ordered = new ArrayList<>(tasks);
        Collections.sort(ordered, new Comparator<CropTask>() {
            @Override
            public int compare(CropTask left, CropTask right) {
                long leftArea = (long) left.crop.getWidth() * left.crop.getHeight();
                long rightArea = (long) right.crop.getWidth() * right.crop.getHeight();
                if (leftArea == rightArea) {
                    return right.recognitionWidth - left.recognitionWidth;
                }
                return leftArea < rightArea ? 1 : -1;
            }
        });
        int targetSize = Math.min(
                ordered.size(),
                Math.max(MOST_CLS_MIN_SAMPLES, Math.min(MOST_CLS_MAX_SAMPLES, (tasks.size() + 5) / 6))
        );
        return new ArrayList<>(ordered.subList(0, targetSize));
    }

    private MajorityVote evaluateMajorityVote(List<CropTask> tasks) {
        int confidentZero = 0;
        int confident180 = 0;
        float confidenceSum = 0f;
        for (CropTask task : tasks) {
            if (task.rotationConfidence < config.clsThresh) {
                continue;
            }
            confidenceSum += task.rotationConfidence;
            if (task.rotationLabel == 180f) {
                confident180++;
            } else {
                confidentZero++;
            }
        }
        int confidentVotes = confidentZero + confident180;
        if (confidentVotes < Math.max(2, tasks.size() / 2)) {
            return MajorityVote.none();
        }
        int dominantVotes = Math.max(confidentZero, confident180);
        if (dominantVotes < Math.ceil(confidentVotes * MOST_CLS_DOMINANT_RATIO)) {
            return MajorityVote.none();
        }
        float dominantLabel = confident180 > confidentZero ? 180f : 0f;
        float confidence = confidentVotes == 0 ? 0f : confidenceSum / confidentVotes;
        return new MajorityVote(dominantLabel, confidence, true);
    }

    private void applyMajorityRotation(List<CropTask> tasks, MajorityVote vote) {
        for (CropTask task : tasks) {
            if (vote.label == 180f) {
                if (task.bitmapForRecognition == task.crop) {
                    task.setRotation(BitmapImageUtils.rotate180(task.crop), 180f, vote.confidence);
                } else {
                    task.setRotation(task.bitmapForRecognition, 180f, vote.confidence);
                }
            } else {
                task.setRotation(task.crop, 0f, vote.confidence);
            }
        }
    }

    private RecognizeMetrics recognizeTasks(List<CropTask> tasks, float scoreThreshold) throws Exception {
        if (recParallelSession != null && recExecutor != null && tasks.size() >= MAX_REC_BATCH_SIZE * 2) {
            return recognizeTasksParallel(tasks, scoreThreshold);
        }
        return recognizeTasksWithSession(tasks, scoreThreshold, recSession, recInputName, recTensorPool, false);
    }

    private RecognizeMetrics recognizeTasksParallel(List<CropTask> tasks, final float scoreThreshold) throws Exception {
        TaskSplit split = splitTasksForParallelRecognition(tasks);
        Future<RecognizeMetrics> leftFuture = recExecutor.submit(new Callable<RecognizeMetrics>() {
            @Override
            public RecognizeMetrics call() throws Exception {
                return recognizeTasksWithSession(split.left, scoreThreshold, recSession, recInputName, recTensorPool, false);
            }
        });
        Future<RecognizeMetrics> rightFuture = recExecutor.submit(new Callable<RecognizeMetrics>() {
            @Override
            public RecognizeMetrics call() throws Exception {
                return recognizeTasksWithSession(split.right, scoreThreshold, recParallelSession, recParallelInputName, new FloatBufferPool(), false);
            }
        });
        try {
            RecognizeMetrics left = leftFuture.get();
            RecognizeMetrics right = rightFuture.get();
            List<OcrResultItem> merged = new ArrayList<>(left.output.size() + right.output.size());
            merged.addAll(left.output);
            merged.addAll(right.output);
            return new RecognizeMetrics(
                    merged,
                    left.prepareCostNanos + right.prepareCostNanos,
                    left.runCostNanos + right.runCostNanos,
                    true
            );
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new IllegalStateException("parallel recognition interrupted", e);
        } catch (ExecutionException e) {
            Throwable cause = e.getCause();
            if (cause instanceof Exception) {
                throw (Exception) cause;
            }
            throw new IllegalStateException("parallel recognition failed", cause);
        }
    }

    private RecognizeMetrics recognizeTasksWithSession(
            List<CropTask> tasks,
            float scoreThreshold,
            OrtSession session,
            String inputName,
            FloatBufferPool bufferPool,
            boolean parallel) throws Exception {
        List<OcrResultItem> output = new ArrayList<>(tasks.size());
        long prepareCost = 0L;
        long runCost = 0L;
        List<CropTask> orderedTasks = new ArrayList<>(tasks);
        Collections.sort(orderedTasks, new Comparator<CropTask>() {
            @Override
            public int compare(CropTask left, CropTask right) {
                return left.recognitionWidth - right.recognitionWidth;
            }
        });

        for (int start = 0; start < orderedTasks.size();) {
            int batchSize = chooseRecBatchSize(orderedTasks, start);
            int batchWidth = orderedTasks.get(start + batchSize - 1).recognitionWidth;
            int sampleSize = 3 * config.recImageHeight * batchWidth;
            int floatCount = batchSize * sampleSize;
            FloatBuffer tensorBuffer = bufferPool.acquire(floatCount);
            zeroBuffer(tensorBuffer, floatCount);

            long prepareStartedAt = now();
            for (int i = 0; i < batchSize; i++) {
                CropTask task = orderedTasks.get(start + i);
                PpocrTensorizer.write(
                        task.bitmapForRecognition,
                        config.recImageHeight,
                        task.recognitionWidth,
                        batchWidth,
                        tensorBuffer,
                        i * sampleSize
                );
            }
            prepareCost += now() - prepareStartedAt;
            tensorBuffer.position(0);

            float[][][] logits;
            long runStartedAt = now();
            try (OnnxTensor tensor = OnnxTensor.createTensor(
                    environment,
                    tensorBuffer,
                    new long[]{batchSize, 3, config.recImageHeight, batchWidth}
            );
                 OrtSession.Result result = session.run(Collections.singletonMap(inputName, tensor))) {
                logits = extractRecBatchLogits(result.get(0).getValue());
            }
            runCost += now() - runStartedAt;

            for (int i = 0; i < batchSize && i < logits.length; i++) {
                CtcLabelDecoder.DecodeResult decodeResult = decoder.decode(logits[i]);
                if (decodeResult.text.isEmpty() || decodeResult.score < scoreThreshold) {
                    continue;
                }
                CropTask task = orderedTasks.get(start + i);
                output.add(new OcrResultItem(
                        decodeResult.text,
                        decodeResult.score,
                        task.box.box,
                        task.box.angle,
                        task.box.score,
                        task.rotationLabel,
                        task.rotationConfidence
                ));
            }
            start += batchSize;
        }
        return new RecognizeMetrics(output, prepareCost, runCost, parallel);
    }

    private TaskSplit splitTasksForParallelRecognition(List<CropTask> tasks) {
        List<CropTask> sorted = new ArrayList<>(tasks);
        Collections.sort(sorted, new Comparator<CropTask>() {
            @Override
            public int compare(CropTask left, CropTask right) {
                return right.recognitionWidth - left.recognitionWidth;
            }
        });
        List<CropTask> left = new ArrayList<>();
        List<CropTask> right = new ArrayList<>();
        int leftWeight = 0;
        int rightWeight = 0;
        for (CropTask task : sorted) {
            if (leftWeight <= rightWeight) {
                left.add(task);
                leftWeight += task.recognitionWidth;
            } else {
                right.add(task);
                rightWeight += task.recognitionWidth;
            }
        }
        return new TaskSplit(left, right);
    }

    private int chooseRecBatchSize(List<CropTask> orderedTasks, int start) {
        int endExclusive = Math.min(orderedTasks.size(), start + MAX_REC_BATCH_SIZE);
        int chosen = 1;
        for (int idx = start + 1; idx < endExclusive; idx++) {
            int count = idx - start + 1;
            int width = orderedTasks.get(idx).recognitionWidth;
            if (count * width > REC_BATCH_WIDTH_BUDGET) {
                break;
            }
            chosen = count;
        }
        return chosen;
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
        if (value instanceof float[]) {
            return new float[][]{(float[]) value};
        }
        throw new IllegalStateException("unexpected cls output type: " + value.getClass().getName());
    }

    private float[][][] extractRecBatchLogits(Object value) {
        if (value instanceof float[][][]) {
            return (float[][][]) value;
        }
        if (value instanceof float[][]) {
            return new float[][][]{(float[][]) value};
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

    @Override
    public void close() throws Exception {
        ready = false;
        closeQuietly(clsSession);
        closeQuietly(recParallelSession);
        closeQuietly(recSession);
        closeQuietly(detSession);
        if (recExecutor != null) {
            recExecutor.shutdownNow();
            recExecutor = null;
        }
        clsSession = null;
        recParallelSession = null;
        recSession = null;
        detSession = null;
        clsInputName = null;
        recParallelInputName = null;
        recInputName = null;
        detInputName = null;
        resolvedModels = null;
        availableProviders = null;
    }

    private void closeQuietly(AutoCloseable closeable) throws Exception {
        if (closeable != null) {
            closeable.close();
        }
    }

    private void closeQuietlyNoThrow(AutoCloseable closeable) {
        if (closeable == null) {
            return;
        }
        try {
            closeable.close();
        } catch (Exception ignored) {
        }
    }

    private void recycleTasks(List<CropTask> tasks) {
        for (CropTask task : tasks) {
            task.recycle();
        }
    }

    private void zeroBuffer(FloatBuffer buffer, int count) {
        for (int i = 0; i < count; i++) {
            buffer.put(i, 0f);
        }
        buffer.position(0);
    }

    private void logDetect(
            DetectRequest request,
            int boxCount,
            int cropCount,
            int keptCount,
            long detPrepCost,
            long detRunCost,
            long postCost,
            long cropCost,
            ClassifyMetrics classifyMetrics,
            long recWallCost,
            long recPrepCostSum,
            long recRunCostSum,
            boolean recParallel,
            long sortCost,
            long totalCost) {
        Log.d(TAG, "detect total=" + formatMillis(totalCost) + "ms"
                + ", boxes=" + boxCount
                + ", crops=" + cropCount
                + ", kept=" + keptCount
                + ", doCls=" + request.doCls
                + ", mostCls=" + request.mostCls
                + ", clsLoaded=" + (clsSession != null)
                + ", clsMode=" + classifyMetrics.mode
                + ", clsSampled=" + classifyMetrics.sampledCount
                + ", detPrep=" + formatMillis(detPrepCost) + "ms"
                + ", detRun=" + formatMillis(detRunCost) + "ms"
                + ", post=" + formatMillis(postCost) + "ms"
                + ", crop=" + formatMillis(cropCost) + "ms"
                + ", clsPrep=" + formatMillis(classifyMetrics.prepareCostNanos) + "ms"
                + ", clsRun=" + formatMillis(classifyMetrics.runCostNanos) + "ms"
                + ", recParallel=" + recParallel
                + ", recWall=" + formatMillis(recWallCost) + "ms"
                + ", recPrepSum=" + formatMillis(recPrepCostSum) + "ms"
                + ", recRunSum=" + formatMillis(recRunCostSum) + "ms"
                + ", sort=" + formatMillis(sortCost) + "ms");
    }

    private static long now() {
        return SystemClock.elapsedRealtimeNanos();
    }

    private static String formatMillis(long nanos) {
        return String.format(Locale.US, "%.1f", nanos / 1_000_000d);
    }

    private static final class CropCollection {
        final List<CropTask> tasks;
        final long cropCostNanos;

        private CropCollection(List<CropTask> tasks, long cropCostNanos) {
            this.tasks = tasks;
            this.cropCostNanos = cropCostNanos;
        }
    }

    private static final class ClassifyMetrics {
        final long prepareCostNanos;
        final long runCostNanos;
        final String mode;
        final int sampledCount;

        private ClassifyMetrics(long prepareCostNanos, long runCostNanos, String mode, int sampledCount) {
            this.prepareCostNanos = prepareCostNanos;
            this.runCostNanos = runCostNanos;
            this.mode = mode;
            this.sampledCount = sampledCount;
        }

        private ClassifyMetrics withMode(String mode, int sampledCount) {
            return new ClassifyMetrics(prepareCostNanos, runCostNanos, mode, sampledCount);
        }

        private ClassifyMetrics merge(ClassifyMetrics other, String mode, int sampledCount) {
            return new ClassifyMetrics(
                    prepareCostNanos + other.prepareCostNanos,
                    runCostNanos + other.runCostNanos,
                    mode,
                    sampledCount
            );
        }

        private static ClassifyMetrics disabled() {
            return new ClassifyMetrics(0L, 0L, "disabled", 0);
        }
    }

    private static final class RecognizeMetrics {
        final List<OcrResultItem> output;
        final long prepareCostNanos;
        final long runCostNanos;
        final boolean parallel;

        private RecognizeMetrics(List<OcrResultItem> output, long prepareCostNanos, long runCostNanos, boolean parallel) {
            this.output = output;
            this.prepareCostNanos = prepareCostNanos;
            this.runCostNanos = runCostNanos;
            this.parallel = parallel;
        }
    }

    private static final class MajorityVote {
        final float label;
        final float confidence;
        final boolean strongConsensus;

        private MajorityVote(float label, float confidence, boolean strongConsensus) {
            this.label = label;
            this.confidence = confidence;
            this.strongConsensus = strongConsensus;
        }

        private static MajorityVote none() {
            return new MajorityVote(0f, 0f, false);
        }
    }

    private static final class TaskSplit {
        final List<CropTask> left;
        final List<CropTask> right;

        private TaskSplit(List<CropTask> left, List<CropTask> right) {
            this.left = left;
            this.right = right;
        }
    }

    private static final class CropTask {
        final DbPostProcessor.BoxInfo box;
        final Bitmap crop;
        final int recognitionWidth;
        Bitmap bitmapForRecognition;
        float rotationLabel;
        float rotationConfidence;

        private CropTask(DbPostProcessor.BoxInfo box, Bitmap crop, int recognitionWidth) {
            this.box = box;
            this.crop = crop;
            this.recognitionWidth = recognitionWidth;
            this.bitmapForRecognition = crop;
        }

        private void setRotation(Bitmap bitmap, float rotationLabel, float rotationConfidence) {
            if (bitmapForRecognition != null && bitmapForRecognition != crop && bitmapForRecognition != bitmap && !bitmapForRecognition.isRecycled()) {
                bitmapForRecognition.recycle();
            }
            this.bitmapForRecognition = bitmap;
            this.rotationLabel = rotationLabel;
            this.rotationConfidence = rotationConfidence;
        }

        private void recycle() {
            if (bitmapForRecognition != null && bitmapForRecognition != crop && !bitmapForRecognition.isRecycled()) {
                bitmapForRecognition.recycle();
            }
            if (!crop.isRecycled()) {
                crop.recycle();
            }
        }
    }
}

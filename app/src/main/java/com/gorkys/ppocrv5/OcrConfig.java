package com.gorkys.ppocrv5;

import org.json.JSONException;
import org.json.JSONObject;

final class OcrConfig {
    static final String DEFAULT_BACKEND = "onnxruntime";
    static final String DEFAULT_MODELS = "default";
    static final String DEFAULT_MODEL_NAME = "v5";
    static final String DEFAULT_LABELS_FILE = "ppocrv5_dict.txt";
    static final String DEFAULT_CPU_POWER_MODE = "LITE_POWER_NO_BIND";
    static final int DEFAULT_THREADS = 4;
    static final int DEFAULT_DET_LIMIT_SIDE_LEN = 960;
    static final float DEFAULT_DET_THRESH = 0.3f;
    static final float DEFAULT_DET_BOX_THRESH = 0.6f;
    static final float DEFAULT_DET_UNCLIP_RATIO = 1.5f;
    static final float DEFAULT_REC_SCORE_THRESH = 0.0f;
    static final float DEFAULT_CLS_THRESH = 0.9f;
    static final int DEFAULT_REC_HEIGHT = 48;
    static final int DEFAULT_REC_WIDTH = 320;
    static final int DEFAULT_CLS_HEIGHT = 80;
    static final int DEFAULT_CLS_WIDTH = 160;

    final String backend;
    final String models;
    final String detModel;
    final String recModel;
    final String clsModel;
    final String labelsFile;
    final String cpuPowerMode;
    final int parallelThreads;
    final int detLimitSideLen;
    final int recImageHeight;
    final int recImageWidth;
    final int clsImageHeight;
    final int clsImageWidth;
    final float detThresh;
    final float detBoxThresh;
    final float detUnclipRatio;
    final float recScoreThresh;
    final float clsThresh;
    final boolean useOpenCL;
    final boolean enableClassifier;

    private OcrConfig(
            String backend,
            String models,
            String detModel,
            String recModel,
            String clsModel,
            String labelsFile,
            String cpuPowerMode,
            int parallelThreads,
            int detLimitSideLen,
            int recImageHeight,
            int recImageWidth,
            int clsImageHeight,
            int clsImageWidth,
            float detThresh,
            float detBoxThresh,
            float detUnclipRatio,
            float recScoreThresh,
            float clsThresh,
            boolean useOpenCL,
            boolean enableClassifier) {
        this.backend = backend;
        this.models = models;
        this.detModel = detModel;
        this.recModel = recModel;
        this.clsModel = clsModel;
        this.labelsFile = labelsFile;
        this.cpuPowerMode = cpuPowerMode;
        this.parallelThreads = parallelThreads;
        this.detLimitSideLen = detLimitSideLen;
        this.recImageHeight = recImageHeight;
        this.recImageWidth = recImageWidth;
        this.clsImageHeight = clsImageHeight;
        this.clsImageWidth = clsImageWidth;
        this.detThresh = detThresh;
        this.detBoxThresh = detBoxThresh;
        this.detUnclipRatio = detUnclipRatio;
        this.recScoreThresh = recScoreThresh;
        this.clsThresh = clsThresh;
        this.useOpenCL = useOpenCL;
        this.enableClassifier = enableClassifier;
    }

    static OcrConfig fromJson(String json) throws JSONException {
        JSONObject object = json == null || json.trim().isEmpty() ? new JSONObject() : new JSONObject(json);
        return new OcrConfig(
                object.optString("backend", DEFAULT_BACKEND),
                object.optString("models", DEFAULT_MODELS),
                optNullableString(object, "detModel"),
                optNullableString(object, "recModel"),
                optNullableString(object, "clsModel"),
                optNullableString(object, "labelsFile"),
                object.optString("cpuPowerMode", DEFAULT_CPU_POWER_MODE),
                Math.max(1, object.optInt("parallelThreads", DEFAULT_THREADS)),
                Math.max(32, object.optInt("detLimitSideLen", DEFAULT_DET_LIMIT_SIDE_LEN)),
                Math.max(8, object.optInt("recImageHeight", DEFAULT_REC_HEIGHT)),
                Math.max(32, object.optInt("recImageWidth", DEFAULT_REC_WIDTH)),
                Math.max(8, object.optInt("clsImageHeight", DEFAULT_CLS_HEIGHT)),
                Math.max(32, object.optInt("clsImageWidth", DEFAULT_CLS_WIDTH)),
                (float) object.optDouble("detThresh", DEFAULT_DET_THRESH),
                (float) object.optDouble("detBoxThresh", DEFAULT_DET_BOX_THRESH),
                (float) object.optDouble("detUnclipRatio", DEFAULT_DET_UNCLIP_RATIO),
                (float) object.optDouble("recScoreThresh", DEFAULT_REC_SCORE_THRESH),
                (float) object.optDouble("clsThresh", DEFAULT_CLS_THRESH),
                object.optBoolean("useOpenCL", false),
                object.optBoolean("enableClassifier", true)
        );
    }

    static OcrConfig forPlugin(String modelPath, String modelName, String keysName) {
        return forPlugin(modelPath, modelName, keysName, true);
    }

    static OcrConfig forPlugin(String modelPath, String modelName, String keysName, boolean enableClassifier) {
        String normalizedModelName = normalizeModelName(modelName);
        String normalizedKeysName = keysName == null || keysName.trim().isEmpty() ? DEFAULT_LABELS_FILE : keysName.trim();
        return new OcrConfig(
                DEFAULT_BACKEND,
                modelPath == null || modelPath.trim().isEmpty() ? DEFAULT_MODELS : modelPath.trim(),
                normalizedModelName + "_det.onnx",
                normalizedModelName + "_rec.onnx",
                normalizedModelName + "_cls.onnx",
                normalizedKeysName,
                DEFAULT_CPU_POWER_MODE,
                DEFAULT_THREADS,
                DEFAULT_DET_LIMIT_SIDE_LEN,
                DEFAULT_REC_HEIGHT,
                DEFAULT_REC_WIDTH,
                DEFAULT_CLS_HEIGHT,
                DEFAULT_CLS_WIDTH,
                DEFAULT_DET_THRESH,
                DEFAULT_DET_BOX_THRESH,
                DEFAULT_DET_UNCLIP_RATIO,
                DEFAULT_REC_SCORE_THRESH,
                DEFAULT_CLS_THRESH,
                false,
                enableClassifier
        );
    }

    static OcrConfig defaultPlugin(boolean enableClassifier) {
        return forPlugin(DEFAULT_MODELS, DEFAULT_MODEL_NAME, DEFAULT_LABELS_FILE, enableClassifier);
    }

    private static String normalizeModelName(String modelName) {
        if (modelName == null || modelName.trim().isEmpty()) {
            return DEFAULT_MODEL_NAME;
        }
        String value = modelName.trim();
        if (value.endsWith("_det") || value.endsWith("_rec") || value.endsWith("_cls")) {
            int index = value.lastIndexOf('_');
            return value.substring(0, index);
        }
        return value;
    }

    private static String optNullableString(JSONObject object, String key) {
        String value = object.optString(key, null);
        if (value == null || value.trim().isEmpty()) {
            return null;
        }
        return value;
    }
}

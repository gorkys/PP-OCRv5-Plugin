package com.gorkys.ppocrv5;

import android.content.Context;
import android.content.res.AssetManager;

import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.FileInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;

final class ModelLocator {
    private static final String DEFAULT_DET_FILE = "v5_det.onnx";
    private static final String DEFAULT_REC_FILE = "v5_rec.onnx";
    private static final String DEFAULT_CLS_FILE = "v5_cls.onnx";
    private static final String DEFAULT_LABELS_FILE = "ppocrv5_dict.txt";

    private ModelLocator() {
    }

    static ResolvedModels resolve(Context context, OcrConfig config) throws IOException {
        String models = config.models == null || config.models.trim().isEmpty() ? OcrConfig.DEFAULT_MODELS : config.models.trim();
        if (OcrConfig.DEFAULT_MODELS.equals(models)) {
            return resolveBundledAssets(context.getAssets(), config);
        }
        File modelDir = new File(models);
        if (!modelDir.isAbsolute()) {
            throw new IOException("unsupported models option: use 'default' or an absolute model directory path.");
        }
        return resolveFromFilesystem(modelDir, config);
    }

    private static ResolvedModels resolveBundledAssets(AssetManager assets, OcrConfig config) throws IOException {
        return resolveFromAssets(assets, "ppocrv5/models/" + OcrConfig.DEFAULT_MODELS, config);
    }

    private static ResolvedModels resolveFromAssets(AssetManager assets, String baseDir, OcrConfig config) throws IOException {
        byte[] detBytes = readAsset(assets, baseDir + "/" + defaultIfNull(config.detModel, DEFAULT_DET_FILE));
        byte[] recBytes = readAsset(assets, baseDir + "/" + defaultIfNull(config.recModel, DEFAULT_REC_FILE));
        byte[] clsBytes = null;
        if (config.enableClassifier) {
            String clsPath = baseDir + "/" + defaultIfNull(config.clsModel, DEFAULT_CLS_FILE);
            try {
                clsBytes = readAsset(assets, clsPath);
            } catch (IOException ignored) {
                clsBytes = null;
            }
        }
        byte[] labelBytes = readAsset(assets, baseDir + "/" + defaultIfNull(config.labelsFile, DEFAULT_LABELS_FILE));
        return new ResolvedModels(detBytes, recBytes, clsBytes, decodeLabels(labelBytes));
    }

    private static ResolvedModels resolveFromFilesystem(File baseDir, OcrConfig config) throws IOException {
        if (!baseDir.exists()) {
            throw new IOException("model directory does not exist: " + baseDir.getAbsolutePath());
        }
        File detFile = resolveFile(baseDir, config.detModel, DEFAULT_DET_FILE);
        File recFile = resolveFile(baseDir, config.recModel, DEFAULT_REC_FILE);
        File clsFile = resolveFile(baseDir, config.clsModel, DEFAULT_CLS_FILE);
        File labelFile = resolveFile(baseDir, config.labelsFile, DEFAULT_LABELS_FILE);

        byte[] detBytes = readFile(detFile);
        byte[] recBytes = readFile(recFile);
        byte[] clsBytes = null;
        if (config.enableClassifier && clsFile.exists()) {
            clsBytes = readFile(clsFile);
        }
        byte[] labels = readFile(labelFile);
        return new ResolvedModels(detBytes, recBytes, clsBytes, decodeLabels(labels));
    }

    private static File resolveFile(File baseDir, String customPath, String defaultName) {
        if (customPath == null || customPath.trim().isEmpty()) {
            return new File(baseDir, defaultName);
        }
        File file = new File(customPath);
        return file.isAbsolute() ? file : new File(baseDir, customPath);
    }

    private static String defaultIfNull(String value, String defaultValue) {
        return value == null || value.trim().isEmpty() ? defaultValue : value;
    }

    private static byte[] readAsset(AssetManager assets, String path) throws IOException {
        try (InputStream inputStream = assets.open(path)) {
            return readAllBytes(inputStream);
        }
    }

    private static byte[] readFile(File file) throws IOException {
        if (!file.exists()) {
            throw new IOException("required file is missing: " + file.getAbsolutePath());
        }
        try (InputStream inputStream = new FileInputStream(file)) {
            return readAllBytes(inputStream);
        }
    }

    private static byte[] readAllBytes(InputStream inputStream) throws IOException {
        ByteArrayOutputStream outputStream = new ByteArrayOutputStream();
        byte[] buffer = new byte[8192];
        int read;
        while ((read = inputStream.read(buffer)) != -1) {
            outputStream.write(buffer, 0, read);
        }
        return outputStream.toByteArray();
    }

    private static List<String> decodeLabels(byte[] bytes) {
        String text = new String(bytes, StandardCharsets.UTF_8);
        String[] lines = text.split("\\r?\\n");
        List<String> labels = new ArrayList<>();
        for (String line : lines) {
            String trimmed = line.trim();
            if (!trimmed.isEmpty()) {
                labels.add(trimmed);
            }
        }
        if (labels.isEmpty()) {
            throw new IllegalArgumentException("labels file is empty");
        }
        return labels;
    }

    static final class ResolvedModels {
        final byte[] detModel;
        final byte[] recModel;
        final byte[] clsModel;
        final List<String> labels;

        ResolvedModels(byte[] detModel, byte[] recModel, byte[] clsModel, List<String> labels) {
            this.detModel = detModel;
            this.recModel = recModel;
            this.clsModel = clsModel;
            this.labels = labels;
        }
    }
}

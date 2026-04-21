package com.gorkys.ppocrv5;

import android.content.Context;
import android.content.res.AssetManager;

import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;

final class ModelLocator {
    private static final String DEFAULT_ASSET_BASE_DIR = "ppocrv5/models/" + OcrConfig.DEFAULT_MODELS;
    private static final String EXTRACT_DIR_NAME = "ppocrv5-model-cache-v" + BuildConfig.VERSION_CODE;
    private static final String DEFAULT_DET_FILE = "v5_det.onnx";
    private static final String DEFAULT_REC_FILE = "v5_rec.onnx";
    private static final String DEFAULT_CLS_FILE = "v5_cls.onnx";
    private static final String DEFAULT_LABELS_FILE = "ppocrv5_dict.txt";

    private ModelLocator() {
    }

    static ResolvedModels resolve(Context context, OcrConfig config) throws IOException {
        String models = config.models == null || config.models.trim().isEmpty() ? OcrConfig.DEFAULT_MODELS : config.models.trim();
        if (OcrConfig.DEFAULT_MODELS.equals(models)) {
            return resolveBundledAssets(context, context.getAssets(), config);
        }
        File modelDir = new File(models);
        if (!modelDir.isAbsolute()) {
            throw new IOException("unsupported models option: use 'default' or an absolute model directory path.");
        }
        return resolveFromFilesystem(modelDir, config);
    }

    private static ResolvedModels resolveBundledAssets(Context context, AssetManager assets, OcrConfig config) throws IOException {
        try {
            File baseDir = resolveBundledModelCacheDir(context);
            File detFile = ensureAssetFile(
                    assets,
                    DEFAULT_ASSET_BASE_DIR + "/" + defaultIfNull(config.detModel, DEFAULT_DET_FILE),
                    new File(baseDir, defaultIfNull(config.detModel, DEFAULT_DET_FILE))
            );
            File recFile = ensureAssetFile(
                    assets,
                    DEFAULT_ASSET_BASE_DIR + "/" + defaultIfNull(config.recModel, DEFAULT_REC_FILE),
                    new File(baseDir, defaultIfNull(config.recModel, DEFAULT_REC_FILE))
            );
            File clsFile = maybeEnsureAssetFile(
                    assets,
                    DEFAULT_ASSET_BASE_DIR + "/" + defaultIfNull(config.clsModel, DEFAULT_CLS_FILE),
                    new File(baseDir, defaultIfNull(config.clsModel, DEFAULT_CLS_FILE))
            );
            File labelFile = ensureAssetFile(
                    assets,
                    DEFAULT_ASSET_BASE_DIR + "/" + defaultIfNull(config.labelsFile, DEFAULT_LABELS_FILE),
                    new File(baseDir, defaultIfNull(config.labelsFile, DEFAULT_LABELS_FILE))
            );
            return new ResolvedModels(
                    detFile.getAbsolutePath(),
                    null,
                    recFile.getAbsolutePath(),
                    null,
                    clsFile == null ? null : clsFile.getAbsolutePath(),
                    null,
                    decodeLabels(readFile(labelFile))
            );
        } catch (IOException ignored) {
            return resolveBundledAssetsInMemory(assets, config);
        }
    }

    private static File resolveBundledModelCacheDir(Context context) throws IOException {
        String dirName = EXTRACT_DIR_NAME + "-" + OcrConfig.DEFAULT_MODELS;
        try {
            File dir = context.getDir(dirName, Context.MODE_PRIVATE);
            if (dir != null && (dir.isDirectory() || dir.mkdirs())) {
                return dir;
            }
        } catch (Exception ignored) {
            // Fallback below.
        }

        File cacheRoot = context.getCacheDir();
        if (cacheRoot != null) {
            File fallbackDir = new File(cacheRoot, dirName);
            ensureDirectory(fallbackDir);
            return fallbackDir;
        }
        throw new IOException("failed to resolve model cache directory");
    }

    private static ResolvedModels resolveFromFilesystem(File baseDir, OcrConfig config) throws IOException {
        if (!baseDir.exists()) {
            throw new IOException("model directory does not exist: " + baseDir.getAbsolutePath());
        }
        File detFile = resolveFile(baseDir, config.detModel, DEFAULT_DET_FILE);
        File recFile = resolveFile(baseDir, config.recModel, DEFAULT_REC_FILE);
        File clsFile = resolveOptionalFile(baseDir, config.clsModel, DEFAULT_CLS_FILE);
        File labelFile = resolveFile(baseDir, config.labelsFile, DEFAULT_LABELS_FILE);
        return new ResolvedModels(
                detFile.getAbsolutePath(),
                null,
                recFile.getAbsolutePath(),
                null,
                clsFile == null ? null : clsFile.getAbsolutePath(),
                null,
                decodeLabels(readFile(labelFile))
        );
    }

    private static ResolvedModels resolveBundledAssetsInMemory(AssetManager assets, OcrConfig config) throws IOException {
        byte[] detBytes = readAsset(assets, DEFAULT_ASSET_BASE_DIR + "/" + defaultIfNull(config.detModel, DEFAULT_DET_FILE));
        byte[] recBytes = readAsset(assets, DEFAULT_ASSET_BASE_DIR + "/" + defaultIfNull(config.recModel, DEFAULT_REC_FILE));
        byte[] clsBytes = maybeReadAsset(assets, DEFAULT_ASSET_BASE_DIR + "/" + defaultIfNull(config.clsModel, DEFAULT_CLS_FILE));
        byte[] labelBytes = readAsset(assets, DEFAULT_ASSET_BASE_DIR + "/" + defaultIfNull(config.labelsFile, DEFAULT_LABELS_FILE));
        return new ResolvedModels(
                null,
                detBytes,
                null,
                recBytes,
                null,
                clsBytes,
                decodeLabels(labelBytes)
        );
    }

    private static File resolveFile(File baseDir, String customPath, String defaultName) {
        if (customPath == null || customPath.trim().isEmpty()) {
            return new File(baseDir, defaultName);
        }
        File file = new File(customPath);
        return file.isAbsolute() ? file : new File(baseDir, customPath);
    }

    private static File resolveOptionalFile(File baseDir, String customPath, String defaultName) {
        File file = resolveFile(baseDir, customPath, defaultName);
        return file.exists() ? file : null;
    }

    private static String defaultIfNull(String value, String defaultValue) {
        return value == null || value.trim().isEmpty() ? defaultValue : value;
    }

    private static File ensureAssetFile(AssetManager assets, String assetPath, File targetFile) throws IOException {
        if (targetFile.exists() && targetFile.isFile() && targetFile.length() > 0) {
            return targetFile;
        }
        File parent = targetFile.getParentFile();
        if (parent != null) {
            ensureDirectory(parent);
        }
        File tempFile = new File(targetFile.getAbsolutePath() + ".tmp");
        try (InputStream inputStream = assets.open(assetPath);
             FileOutputStream outputStream = new FileOutputStream(tempFile, false)) {
            byte[] buffer = new byte[8192];
            int read;
            while ((read = inputStream.read(buffer)) != -1) {
                outputStream.write(buffer, 0, read);
            }
            outputStream.getFD().sync();
        }
        if (targetFile.exists() && !targetFile.delete()) {
            throw new IOException("failed to replace cached asset: " + targetFile.getAbsolutePath());
        }
        if (!tempFile.renameTo(targetFile)) {
            throw new IOException("failed to move cached asset into place: " + targetFile.getAbsolutePath());
        }
        return targetFile;
    }

    private static File maybeEnsureAssetFile(AssetManager assets, String assetPath, File targetFile) throws IOException {
        try {
            return ensureAssetFile(assets, assetPath, targetFile);
        } catch (IOException ignored) {
            return null;
        }
    }

    private static byte[] readAsset(AssetManager assets, String path) throws IOException {
        try (InputStream inputStream = assets.open(path)) {
            return readAllBytes(inputStream);
        }
    }

    private static byte[] maybeReadAsset(AssetManager assets, String path) throws IOException {
        try {
            return readAsset(assets, path);
        } catch (IOException ignored) {
            return null;
        }
    }

    private static void ensureDirectory(File directory) throws IOException {
        if (directory.exists()) {
            if (!directory.isDirectory()) {
                throw new IOException("path is not a directory: " + directory.getAbsolutePath());
            }
            return;
        }
        if (!directory.mkdirs() && !directory.isDirectory()) {
            throw new IOException("failed to create directory: " + directory.getAbsolutePath());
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
        final String detModelPath;
        final byte[] detModelBytes;
        final String recModelPath;
        final byte[] recModelBytes;
        final String clsModelPath;
        final byte[] clsModelBytes;
        final List<String> labels;

        ResolvedModels(
                String detModelPath,
                byte[] detModelBytes,
                String recModelPath,
                byte[] recModelBytes,
                String clsModelPath,
                byte[] clsModelBytes,
                List<String> labels) {
            this.detModelPath = detModelPath;
            this.detModelBytes = detModelBytes;
            this.recModelPath = recModelPath;
            this.recModelBytes = recModelBytes;
            this.clsModelPath = clsModelPath;
            this.clsModelBytes = clsModelBytes;
            this.labels = labels;
        }
    }
}

package com.gorkys.ppocrv5;

import android.graphics.Bitmap;

import java.nio.FloatBuffer;

final class DetPreprocessor {
    private static final float[] MEAN = {0.485f, 0.456f, 0.406f};
    private static final float[] STD = {0.229f, 0.224f, 0.225f};

    private DetPreprocessor() {
    }

    static Result prepare(Bitmap source, int limitSideLen, FloatBufferPool bufferPool) {
        Bitmap bitmap = BitmapImageUtils.ensureArgb8888(source);
        boolean copied = bitmap != source;
        int originalWidth = bitmap.getWidth();
        int originalHeight = bitmap.getHeight();
        float ratio = 1f;
        int maxSide = Math.max(originalWidth, originalHeight);
        if (maxSide > limitSideLen) {
            ratio = limitSideLen / (float) maxSide;
        }
        int resizedWidth = normalizeDetSize(Math.round(originalWidth * ratio));
        int resizedHeight = normalizeDetSize(Math.round(originalHeight * ratio));
        Bitmap resized = resizedWidth == originalWidth && resizedHeight == originalHeight
                ? bitmap
                : Bitmap.createScaledBitmap(bitmap, resizedWidth, resizedHeight, true);
        if (resized != bitmap && copied) {
            bitmap.recycle();
        }

        int[] pixels = new int[resizedWidth * resizedHeight];
        resized.getPixels(pixels, 0, resizedWidth, 0, 0, resizedWidth, resizedHeight);
        FloatBuffer tensor = bufferPool.acquire(3 * resizedWidth * resizedHeight);
        int area = resizedWidth * resizedHeight;
        for (int i = 0; i < pixels.length; i++) {
            int pixel = pixels[i];
            float r = ((pixel >> 16) & 0xFF) / 255f;
            float g = ((pixel >> 8) & 0xFF) / 255f;
            float b = (pixel & 0xFF) / 255f;
            tensor.put(i, (r - MEAN[0]) / STD[0]);
            tensor.put(area + i, (g - MEAN[1]) / STD[1]);
            tensor.put(2 * area + i, (b - MEAN[2]) / STD[2]);
        }
        tensor.position(0);
        if (resized != source && !resized.isRecycled()) {
            resized.recycle();
        }
        return new Result(tensor, new long[]{1, 3, resizedHeight, resizedWidth}, originalWidth, originalHeight, resizedWidth, resizedHeight);
    }

    private static int normalizeDetSize(int value) {
        int normalized = Math.max(32, Math.round(value / 32f) * 32);
        return Math.max(32, normalized);
    }

    static final class Result {
        final FloatBuffer tensor;
        final long[] shape;
        final int originalWidth;
        final int originalHeight;
        final int resizedWidth;
        final int resizedHeight;

        Result(FloatBuffer tensor, long[] shape, int originalWidth, int originalHeight, int resizedWidth, int resizedHeight) {
            this.tensor = tensor;
            this.shape = shape;
            this.originalWidth = originalWidth;
            this.originalHeight = originalHeight;
            this.resizedWidth = resizedWidth;
            this.resizedHeight = resizedHeight;
        }
    }
}

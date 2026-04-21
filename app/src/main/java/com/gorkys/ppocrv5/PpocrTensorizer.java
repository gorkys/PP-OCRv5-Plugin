package com.gorkys.ppocrv5;

import android.graphics.Bitmap;

import java.nio.FloatBuffer;

final class PpocrTensorizer {
    private PpocrTensorizer() {
    }

    static int computeInputWidth(Bitmap source, int targetHeight, int maxWidth) {
        float ratio = source.getWidth() / (float) Math.max(1, source.getHeight());
        return Math.min(maxWidth, Math.max(1, Math.round(targetHeight * ratio)));
    }

    static void write(Bitmap source, int targetHeight, int resizedWidth, int tensorWidth, FloatBuffer tensor, int sampleOffset) {
        Bitmap bitmap = BitmapImageUtils.ensureArgb8888(source);
        boolean copied = bitmap != source;
        Bitmap resized = resizedWidth == bitmap.getWidth() && targetHeight == bitmap.getHeight()
                ? bitmap
                : Bitmap.createScaledBitmap(bitmap, resizedWidth, targetHeight, true);
        if (resized != bitmap && copied) {
            bitmap.recycle();
        }

        int[] pixels = new int[resizedWidth * targetHeight];
        resized.getPixels(pixels, 0, resizedWidth, 0, 0, resizedWidth, targetHeight);
        int plane = tensorWidth * targetHeight;
        for (int y = 0; y < targetHeight; y++) {
            int rowOffset = y * resizedWidth;
            for (int x = 0; x < resizedWidth; x++) {
                int index = rowOffset + x;
                int pixel = pixels[index];
                float r = (((pixel >> 16) & 0xFF) / 255f - 0.5f) / 0.5f;
                float g = (((pixel >> 8) & 0xFF) / 255f - 0.5f) / 0.5f;
                float b = (((pixel) & 0xFF) / 255f - 0.5f) / 0.5f;
                int chwIndex = sampleOffset + y * tensorWidth + x;
                tensor.put(chwIndex, r);
                tensor.put(sampleOffset + plane + y * tensorWidth + x, g);
                tensor.put(sampleOffset + 2 * plane + y * tensorWidth + x, b);
            }
        }
        if (resized != source && !resized.isRecycled()) {
            resized.recycle();
        }
    }
}

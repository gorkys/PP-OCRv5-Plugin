package com.gorkys.ppocrv5;

import android.graphics.Bitmap;

import java.nio.FloatBuffer;

final class ClsTensorizer {
    private static final float[] MEAN = {0.485f, 0.456f, 0.406f};
    private static final float[] STD = {0.229f, 0.224f, 0.225f};

    private ClsTensorizer() {
    }

    static void write(Bitmap source, int targetHeight, int targetWidth, FloatBuffer tensor, int sampleOffset) {
        Bitmap bitmap = BitmapImageUtils.ensureArgb8888(source);
        boolean copied = bitmap != source;
        Bitmap resized = targetWidth == bitmap.getWidth() && targetHeight == bitmap.getHeight()
                ? bitmap
                : Bitmap.createScaledBitmap(bitmap, targetWidth, targetHeight, true);
        if (resized != bitmap && copied) {
            bitmap.recycle();
        }

        int[] pixels = new int[targetWidth * targetHeight];
        resized.getPixels(pixels, 0, targetWidth, 0, 0, targetWidth, targetHeight);
        int plane = targetWidth * targetHeight;
        for (int i = 0; i < pixels.length; i++) {
            int pixel = pixels[i];
            float r = ((pixel >> 16) & 0xFF) / 255f;
            float g = ((pixel >> 8) & 0xFF) / 255f;
            float b = (pixel & 0xFF) / 255f;
            tensor.put(sampleOffset + i, (r - MEAN[0]) / STD[0]);
            tensor.put(sampleOffset + plane + i, (g - MEAN[1]) / STD[1]);
            tensor.put(sampleOffset + 2 * plane + i, (b - MEAN[2]) / STD[2]);
        }
        if (resized != source && !resized.isRecycled()) {
            resized.recycle();
        }
    }
}

package com.gorkys.ppocrv5;

import android.graphics.Bitmap;

final class ClsTensorizer {
    private static final float[] MEAN = {0.485f, 0.456f, 0.406f};
    private static final float[] STD = {0.229f, 0.224f, 0.225f};

    private ClsTensorizer() {
    }

    static PpocrTensorizer.TensorInput prepare(Bitmap source, int targetHeight, int targetWidth) {
        Bitmap bitmap = BitmapImageUtils.ensureArgb8888(source);
        boolean copied = bitmap != source;
        Bitmap resized = Bitmap.createScaledBitmap(bitmap, targetWidth, targetHeight, true);
        if (resized != bitmap && copied) {
            bitmap.recycle();
        }

        int[] pixels = new int[targetWidth * targetHeight];
        resized.getPixels(pixels, 0, targetWidth, 0, 0, targetWidth, targetHeight);
        float[] tensor = new float[3 * targetWidth * targetHeight];
        int plane = targetWidth * targetHeight;
        for (int i = 0; i < pixels.length; i++) {
            int pixel = pixels[i];
            float r = ((pixel >> 16) & 0xFF) / 255f;
            float g = ((pixel >> 8) & 0xFF) / 255f;
            float b = (pixel & 0xFF) / 255f;
            tensor[i] = (r - MEAN[0]) / STD[0];
            tensor[plane + i] = (g - MEAN[1]) / STD[1];
            tensor[2 * plane + i] = (b - MEAN[2]) / STD[2];
        }
        if (resized != source && !resized.isRecycled()) {
            resized.recycle();
        }
        return new PpocrTensorizer.TensorInput(tensor, new long[]{1, 3, targetHeight, targetWidth});
    }
}

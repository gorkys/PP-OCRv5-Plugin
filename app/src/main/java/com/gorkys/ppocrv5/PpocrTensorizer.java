package com.gorkys.ppocrv5;

import android.graphics.Bitmap;

final class PpocrTensorizer {
    private PpocrTensorizer() {
    }

    static TensorInput prepare(Bitmap source, int targetHeight, int targetWidth) {
        Bitmap bitmap = BitmapImageUtils.ensureArgb8888(source);
        boolean copied = bitmap != source;
        float ratio = bitmap.getWidth() / (float) Math.max(1, bitmap.getHeight());
        int resizedWidth = Math.min(targetWidth, Math.max(1, Math.round(targetHeight * ratio)));
        Bitmap resized = Bitmap.createScaledBitmap(bitmap, resizedWidth, targetHeight, true);
        if (resized != bitmap && copied) {
            bitmap.recycle();
        }

        int[] pixels = new int[resizedWidth * targetHeight];
        resized.getPixels(pixels, 0, resizedWidth, 0, 0, resizedWidth, targetHeight);
        float[] tensor = new float[3 * targetWidth * targetHeight];
        int plane = targetWidth * targetHeight;
        for (int y = 0; y < targetHeight; y++) {
            int rowOffset = y * resizedWidth;
            for (int x = 0; x < resizedWidth; x++) {
                int index = rowOffset + x;
                int pixel = pixels[index];
                float r = (((pixel >> 16) & 0xFF) / 255f - 0.5f) / 0.5f;
                float g = (((pixel >> 8) & 0xFF) / 255f - 0.5f) / 0.5f;
                float b = (((pixel) & 0xFF) / 255f - 0.5f) / 0.5f;
                int chwIndex = y * targetWidth + x;
                tensor[chwIndex] = r;
                tensor[plane + chwIndex] = g;
                tensor[2 * plane + chwIndex] = b;
            }
        }
        if (resized != source && !resized.isRecycled()) {
            resized.recycle();
        }
        return new TensorInput(tensor, new long[]{1, 3, targetHeight, targetWidth});
    }

    static final class TensorInput {
        final float[] tensor;
        final long[] shape;

        TensorInput(float[] tensor, long[] shape) {
            this.tensor = tensor;
            this.shape = shape;
        }
    }
}

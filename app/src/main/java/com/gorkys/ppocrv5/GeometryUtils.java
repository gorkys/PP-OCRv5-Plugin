package com.gorkys.ppocrv5;

import android.graphics.Bitmap;

import java.util.Collections;
import java.util.Comparator;
import java.util.List;

final class GeometryUtils {
    private GeometryUtils() {
    }

    static int[] toBounds(float[][] box) {
        float minX = Float.MAX_VALUE;
        float minY = Float.MAX_VALUE;
        float maxX = -Float.MAX_VALUE;
        float maxY = -Float.MAX_VALUE;
        for (float[] point : box) {
            minX = Math.min(minX, point[0]);
            minY = Math.min(minY, point[1]);
            maxX = Math.max(maxX, point[0]);
            maxY = Math.max(maxY, point[1]);
        }
        return new int[]{
                Math.round(minX),
                Math.round(minY),
                Math.round(maxX),
                Math.round(maxY)
        };
    }

    static int[] toBounds(float[][] box, Bitmap bitmap) {
        int[] bounds = toBounds(box);
        bounds[0] = clamp(bounds[0], 0, Math.max(0, bitmap.getWidth() - 1));
        bounds[1] = clamp(bounds[1], 0, Math.max(0, bitmap.getHeight() - 1));
        bounds[2] = clamp(bounds[2], bounds[0] + 1, bitmap.getWidth());
        bounds[3] = clamp(bounds[3], bounds[1] + 1, bitmap.getHeight());
        return bounds;
    }

    static float[] toCenter(float[][] box) {
        float sumX = 0f;
        float sumY = 0f;
        for (float[] point : box) {
            sumX += point[0];
            sumY += point[1];
        }
        return new float[]{sumX / box.length, sumY / box.length};
    }

    static float[][] clipBox(float[][] box, int maxWidth, int maxHeight) {
        float[][] clipped = new float[box.length][2];
        for (int i = 0; i < box.length; i++) {
            clipped[i][0] = clamp(box[i][0], 0f, Math.max(0, maxWidth - 1));
            clipped[i][1] = clamp(box[i][1], 0f, Math.max(0, maxHeight - 1));
        }
        return clipped;
    }

    static void sortReadingOrder(List<OcrResultItem> items) {
        Collections.sort(items, new Comparator<OcrResultItem>() {
            @Override
            public int compare(OcrResultItem left, OcrResultItem right) {
                int deltaY = Math.round(left.center[1] - right.center[1]);
                if (Math.abs(deltaY) > 12) {
                    return deltaY;
                }
                return Math.round(left.center[0] - right.center[0]);
            }
        });
    }

    static int clamp(int value, int min, int max) {
        return Math.max(min, Math.min(max, value));
    }

    static float clamp(float value, float min, float max) {
        return Math.max(min, Math.min(max, value));
    }
}

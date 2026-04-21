package com.gorkys.ppocrv5;

import android.graphics.Bitmap;
import android.graphics.Matrix;
import android.graphics.Rect;

final class BitmapImageUtils {
    private BitmapImageUtils() {
    }

    static PreparedBitmap prepare(Bitmap source, DetectRequest request) {
        if (source == null) {
            throw new IllegalArgumentException("bitmap is null");
        }
        Bitmap working = ensureArgb8888(source);
        boolean owned = working != source;
        int offsetX = 0;
        int offsetY = 0;

        if (request.range != null) {
            Rect range = clampRange(request.range, working.getWidth(), working.getHeight());
            if (range.width() <= 0 || range.height() <= 0) {
                if (owned) {
                    working.recycle();
                }
                throw new IllegalArgumentException("range is out of bitmap bounds");
            }
            Bitmap cropped = Bitmap.createBitmap(working, range.left, range.top, range.width(), range.height());
            if (owned) {
                working.recycle();
            }
            working = ensureArgb8888(cropped);
            owned = true;
            offsetX = range.left;
            offsetY = range.top;
        }

        if (Math.abs(request.scale - 1f) > 1e-6f) {
            int scaledWidth = Math.max(1, Math.round(working.getWidth() * request.scale));
            int scaledHeight = Math.max(1, Math.round(working.getHeight() * request.scale));
            Bitmap scaled = Bitmap.createScaledBitmap(working, scaledWidth, scaledHeight, true);
            if (owned && scaled != working) {
                working.recycle();
            }
            working = ensureArgb8888(scaled);
            owned = true;
        }

        return new PreparedBitmap(working, offsetX, offsetY, request.scale, owned);
    }

    static Bitmap cropByBox(Bitmap source, float[][] box) {
        int[] bounds = GeometryUtils.toBounds(box, source);
        return Bitmap.createBitmap(source, bounds[0], bounds[1], bounds[2] - bounds[0], bounds[3] - bounds[1]);
    }

    static Bitmap rotate180(Bitmap source) {
        Matrix matrix = new Matrix();
        matrix.postRotate(180f);
        Bitmap rotated = Bitmap.createBitmap(source, 0, 0, source.getWidth(), source.getHeight(), matrix, true);
        if (rotated == source) {
            return source;
        }
        Bitmap normalized = ensureArgb8888(rotated);
        if (normalized != rotated && !rotated.isRecycled()) {
            rotated.recycle();
        }
        return normalized;
    }

    static Bitmap ensureArgb8888(Bitmap source) {
        if (source.getConfig() == Bitmap.Config.ARGB_8888 && !source.isRecycled()) {
            return source;
        }
        return source.copy(Bitmap.Config.ARGB_8888, false);
    }

    private static Rect clampRange(Rect range, int maxWidth, int maxHeight) {
        return new Rect(
                GeometryUtils.clamp(range.left, 0, maxWidth),
                GeometryUtils.clamp(range.top, 0, maxHeight),
                GeometryUtils.clamp(range.right, 0, maxWidth),
                GeometryUtils.clamp(range.bottom, 0, maxHeight)
        );
    }

    static final class PreparedBitmap implements AutoCloseable {
        final Bitmap bitmap;
        final int offsetX;
        final int offsetY;
        final float scale;
        final boolean owned;

        PreparedBitmap(Bitmap bitmap, int offsetX, int offsetY, float scale, boolean owned) {
            this.bitmap = bitmap;
            this.offsetX = offsetX;
            this.offsetY = offsetY;
            this.scale = scale;
            this.owned = owned;
        }

        @Override
        public void close() {
            if (owned && bitmap != null && !bitmap.isRecycled()) {
                bitmap.recycle();
            }
        }
    }
}

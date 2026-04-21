package com.gorkys.ppocrv5;

import java.util.ArrayList;
import java.util.List;

public final class CompatOcrResult {
    public final double prob;
    public final String label;
    public final String text;
    public final int rotation;
    public final double rotationConfidence;
    public final double confidence;
    public final String cls_label;
    public final double cls_confidence;
    public final Bounds bounds;
    public final Point[] points;

    private CompatOcrResult(OcrResultItem item) {
        this.prob = item.confidence;
        this.label = item.text;
        this.text = item.text;
        this.rotation = Math.abs(item.rotation - 180f) < 1f ? 180 : 0;
        this.rotationConfidence = item.rotationConfidence;
        this.confidence = item.confidence;
        this.cls_label = String.valueOf(this.rotation);
        this.cls_confidence = item.rotationConfidence;
        this.points = new Point[item.box.length];
        for (int i = 0; i < item.box.length; i++) {
            this.points[i] = new Point(item.box[i][0], item.box[i][1]);
        }
        int[] region = GeometryUtils.toBounds(item.box);
        this.bounds = new Bounds(region[0], region[1], region[2], region[3]);
    }

    static List<CompatOcrResult> from(List<OcrResultItem> items, int offsetX, int offsetY, float scale) {
        List<CompatOcrResult> output = new ArrayList<>(items.size());
        for (OcrResultItem item : items) {
            output.add(new CompatOcrResult(item.remap(offsetX, offsetY, scale)));
        }
        return output;
    }

    public static final class Point {
        public final double x;
        public final double y;

        Point(double x, double y) {
            this.x = x;
            this.y = y;
        }
    }

    public static final class Bounds {
        public final int x;
        public final int y;
        public final int width;
        public final int height;
        public final int x1;
        public final int y1;
        public final double centerX;
        public final double centerY;

        Bounds(int left, int top, int right, int bottom) {
            this.x = left;
            this.y = top;
            this.width = Math.max(0, right - left);
            this.height = Math.max(0, bottom - top);
            this.x1 = right;
            this.y1 = bottom;
            this.centerX = left + width / 2.0d;
            this.centerY = top + height / 2.0d;
        }
    }
}

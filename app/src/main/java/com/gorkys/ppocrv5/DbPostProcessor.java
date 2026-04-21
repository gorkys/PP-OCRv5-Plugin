package com.gorkys.ppocrv5;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.List;

final class DbPostProcessor {
    private static final int[][] DIRECTIONS = {
            {-1, -1}, {-1, 0}, {-1, 1},
            {0, -1}, {0, 1},
            {1, -1}, {1, 0}, {1, 1}
    };

    private DbPostProcessor() {
    }

    static List<BoxInfo> process(
            float[][] scoreMap,
            int resizedWidth,
            int resizedHeight,
            int originalWidth,
            int originalHeight,
            float binaryThresh,
            float boxThresh,
            float unClipRatio) {
        List<BoxInfo> boxes = new ArrayList<>();
        int mapHeight = scoreMap.length;
        int mapWidth = mapHeight == 0 ? 0 : scoreMap[0].length;
        boolean[][] visited = new boolean[mapHeight][mapWidth];
        float scaleX = resizedWidth / (float) Math.max(1, mapWidth);
        float scaleY = resizedHeight / (float) Math.max(1, mapHeight);
        for (int y = 0; y < mapHeight; y++) {
            for (int x = 0; x < mapWidth; x++) {
                if (visited[y][x] || scoreMap[y][x] < binaryThresh) {
                    continue;
                }
                BoxInfo box = collectComponent(scoreMap, visited, x, y, scaleX, scaleY, resizedWidth, resizedHeight, originalWidth, originalHeight, binaryThresh, boxThresh, unClipRatio);
                if (box != null) {
                    boxes.add(box);
                }
            }
        }
        return boxes;
    }

    private static BoxInfo collectComponent(
            float[][] scoreMap,
            boolean[][] visited,
            int startX,
            int startY,
            float scaleX,
            float scaleY,
            int resizedWidth,
            int resizedHeight,
            int originalWidth,
            int originalHeight,
            float binaryThresh,
            float boxThresh,
            float unClipRatio) {
        ArrayDeque<Integer> queue = new ArrayDeque<>();
        ArrayList<float[]> points = new ArrayList<>();
        queue.add(startY * scoreMap[0].length + startX);
        visited[startY][startX] = true;
        float scoreSum = 0f;
        int count = 0;

        while (!queue.isEmpty()) {
            int encoded = queue.removeFirst();
            int y = encoded / scoreMap[0].length;
            int x = encoded % scoreMap[0].length;
            scoreSum += scoreMap[y][x];
            count++;
            points.add(new float[]{
                    (x + 0.5f) * scaleX,
                    (y + 0.5f) * scaleY
            });
            for (int[] direction : DIRECTIONS) {
                int nextX = x + direction[1];
                int nextY = y + direction[0];
                if (nextX < 0 || nextY < 0 || nextY >= scoreMap.length || nextX >= scoreMap[0].length) {
                    continue;
                }
                if (visited[nextY][nextX] || scoreMap[nextY][nextX] < binaryThresh) {
                    continue;
                }
                visited[nextY][nextX] = true;
                queue.add(nextY * scoreMap[0].length + nextX);
            }
        }

        if (count < 6) {
            return null;
        }
        float averageScore = scoreSum / count;
        if (averageScore < boxThresh) {
            return null;
        }
        OrientedBox orientedBox = buildOrientedBox(points, unClipRatio);
        if (orientedBox == null || orientedBox.width < 3f || orientedBox.height < 3f) {
            return null;
        }

        float[][] mapped = new float[4][2];
        for (int i = 0; i < 4; i++) {
            mapped[i][0] = orientedBox.points[i][0] * originalWidth / resizedWidth;
            mapped[i][1] = orientedBox.points[i][1] * originalHeight / resizedHeight;
        }
        mapped = GeometryUtils.clipBox(mapped, originalWidth, originalHeight);
        return new BoxInfo(mapped, averageScore, orientedBox.angle);
    }

    private static OrientedBox buildOrientedBox(List<float[]> points, float expandRatio) {
        if (points.isEmpty()) {
            return null;
        }
        double meanX = 0d;
        double meanY = 0d;
        for (float[] point : points) {
            meanX += point[0];
            meanY += point[1];
        }
        meanX /= points.size();
        meanY /= points.size();

        double covarianceXX = 0d;
        double covarianceYY = 0d;
        double covarianceXY = 0d;
        for (float[] point : points) {
            double dx = point[0] - meanX;
            double dy = point[1] - meanY;
            covarianceXX += dx * dx;
            covarianceYY += dy * dy;
            covarianceXY += dx * dy;
        }
        double angle = 0.5d * Math.atan2(2d * covarianceXY, covarianceXX - covarianceYY);
        double cos = Math.cos(angle);
        double sin = Math.sin(angle);
        double minU = Double.POSITIVE_INFINITY;
        double maxU = Double.NEGATIVE_INFINITY;
        double minV = Double.POSITIVE_INFINITY;
        double maxV = Double.NEGATIVE_INFINITY;
        for (float[] point : points) {
            double dx = point[0] - meanX;
            double dy = point[1] - meanY;
            double u = dx * cos + dy * sin;
            double v = -dx * sin + dy * cos;
            minU = Math.min(minU, u);
            maxU = Math.max(maxU, u);
            minV = Math.min(minV, v);
            maxV = Math.max(maxV, v);
        }
        double width = (maxU - minU) * expandRatio;
        double height = (maxV - minV) * expandRatio;
        if (width <= 0d || height <= 0d) {
            return null;
        }
        double centerU = (maxU + minU) / 2d;
        double centerV = (maxV + minV) / 2d;
        double halfWidth = width / 2d;
        double halfHeight = height / 2d;

        double[][] uvCorners = {
                {centerU - halfWidth, centerV - halfHeight},
                {centerU + halfWidth, centerV - halfHeight},
                {centerU + halfWidth, centerV + halfHeight},
                {centerU - halfWidth, centerV + halfHeight}
        };

        float[][] corners = new float[4][2];
        for (int i = 0; i < uvCorners.length; i++) {
            double u = uvCorners[i][0];
            double v = uvCorners[i][1];
            corners[i][0] = (float) (meanX + u * cos - v * sin);
            corners[i][1] = (float) (meanY + u * sin + v * cos);
        }
        return new OrientedBox(corners, (float) width, (float) height, (float) Math.toDegrees(angle));
    }

    static final class BoxInfo {
        final float[][] box;
        final float score;
        final float angle;

        BoxInfo(float[][] box, float score, float angle) {
            this.box = box;
            this.score = score;
            this.angle = angle;
        }
    }

    private static final class OrientedBox {
        final float[][] points;
        final float width;
        final float height;
        final float angle;

        private OrientedBox(float[][] points, float width, float height, float angle) {
            this.points = points;
            this.width = width;
            this.height = height;
            this.angle = angle;
        }
    }
}

package com.gorkys.ppocrv5;

import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

final class OcrResultItem {
    final String text;
    final float confidence;
    final float[][] box;
    final int[] region;
    final float[] center;
    final float angle;
    final float detScore;
    final float rotation;
    final float rotationConfidence;

    OcrResultItem(String text, float confidence, float[][] box, float angle, float detScore) {
        this(text, confidence, box, angle, detScore, 0f, 0f);
    }

    OcrResultItem(String text, float confidence, float[][] box, float angle, float detScore, float rotation, float rotationConfidence) {
        this.text = text;
        this.confidence = confidence;
        this.box = box;
        this.region = GeometryUtils.toBounds(box);
        this.center = GeometryUtils.toCenter(box);
        this.angle = angle;
        this.detScore = detScore;
        this.rotation = rotation;
        this.rotationConfidence = rotationConfidence;
    }

    OcrResultItem remap(int offsetX, int offsetY, float scale) {
        if (offsetX == 0 && offsetY == 0 && Math.abs(scale - 1f) < 1e-6f) {
            return this;
        }
        float inverseScale = 1f / scale;
        float[][] remapped = new float[box.length][2];
        for (int i = 0; i < box.length; i++) {
            remapped[i][0] = box[i][0] * inverseScale + offsetX;
            remapped[i][1] = box[i][1] * inverseScale + offsetY;
        }
        return new OcrResultItem(text, confidence, remapped, angle, detScore, rotation, rotationConfidence);
    }

    JSONObject toJson() throws JSONException {
        JSONObject object = new JSONObject();
        object.put("text", text);
        object.put("confidence", confidence);
        object.put("detScore", detScore);
        object.put("angle", angle);
        object.put("region", new JSONArray()
                .put(region[0])
                .put(region[1])
                .put(region[2])
                .put(region[3]));
        object.put("center", new JSONArray()
                .put(center[0])
                .put(center[1]));
        JSONArray boxArray = new JSONArray();
        for (float[] point : box) {
            boxArray.put(new JSONArray().put(point[0]).put(point[1]));
        }
        object.put("box", boxArray);
        return object;
    }
}

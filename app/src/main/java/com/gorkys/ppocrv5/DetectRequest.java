package com.gorkys.ppocrv5;

import android.graphics.Bitmap;
import android.graphics.Rect;

import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

final class DetectRequest {
    final float confidence;
    final float scale;
    final Rect range;
    final int maxSideLen;
    final float boxScoreThresh;
    final float boxThresh;
    final float unClipRatio;
    final boolean doCls;
    final boolean mostCls;

    private DetectRequest(
            float confidence,
            float scale,
            Rect range,
            int maxSideLen,
            float boxScoreThresh,
            float boxThresh,
            float unClipRatio,
            boolean doCls,
            boolean mostCls) {
        this.confidence = confidence;
        this.scale = scale;
        this.range = range;
        this.maxSideLen = maxSideLen;
        this.boxScoreThresh = boxScoreThresh;
        this.boxThresh = boxThresh;
        this.unClipRatio = unClipRatio;
        this.doCls = doCls;
        this.mostCls = mostCls;
    }

    static DetectRequest fromJson(String json, float defaultConfidence) throws JSONException {
        JSONObject object = json == null || json.trim().isEmpty() ? new JSONObject() : new JSONObject(json);
        float confidence = (float) object.optDouble("confidence", object.optDouble("minConfidence", defaultConfidence));
        float scale = (float) object.optDouble("scale", 1.0d);
        if (scale <= 0f) {
            throw new IllegalArgumentException("scale must be > 0");
        }
        Rect range = null;
        JSONArray array = object.optJSONArray("range");
        if (array != null) {
            if (array.length() != 4) {
                throw new IllegalArgumentException("range must be [left, top, right, bottom]");
            }
            range = new Rect(
                    array.getInt(0),
                    array.getInt(1),
                    array.getInt(2),
                    array.getInt(3)
            );
        }
        return new DetectRequest(
                confidence,
                scale,
                range,
                Math.max(0, object.optInt("maxSideLen", 0)),
                (float) object.optDouble("boxScoreThresh", OcrConfig.DEFAULT_DET_BOX_THRESH),
                (float) object.optDouble("boxThresh", OcrConfig.DEFAULT_DET_THRESH),
                (float) object.optDouble("unClipRatio", OcrConfig.DEFAULT_DET_UNCLIP_RATIO),
                object.optBoolean("doCls", true),
                object.optBoolean("mostCls", false)
        );
    }

    static DetectRequest fromPluginArgs(
            Bitmap bitmap,
            int[] region,
            boolean scaleUp,
            int maxSideLen,
            int padding,
            float boxScoreThresh,
            float boxThresh,
            float unClipRatio,
            boolean doCls,
            boolean mostCls,
            float defaultConfidence) {
        Rect range = null;
        if (region != null && region.length == 4) {
            range = new Rect(region[0], region[1], region[2], region[3]);
            if (padding > 0) {
                range.inset(-padding, -padding);
            }
        }
        return new DetectRequest(
                defaultConfidence,
                scaleUp ? 2f : 1f,
                range,
                maxSideLen,
                boxScoreThresh > 0f ? boxScoreThresh : OcrConfig.DEFAULT_DET_BOX_THRESH,
                boxThresh > 0f ? boxThresh : OcrConfig.DEFAULT_DET_THRESH,
                unClipRatio > 0f ? unClipRatio : OcrConfig.DEFAULT_DET_UNCLIP_RATIO,
                doCls,
                mostCls
        );
    }
}

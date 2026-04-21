package com.gorkys.ppocrv5;

import android.graphics.Bitmap;

import java.util.List;

interface OcrEngine extends AutoCloseable {
    void init() throws Exception;

    void ensureClassifierReady() throws Exception;

    boolean isReady();

    String getBackendName();

    float getDefaultMinConfidence();

    List<OcrResultItem> detect(Bitmap bitmap, DetectRequest request) throws Exception;

    @Override
    void close() throws Exception;
}

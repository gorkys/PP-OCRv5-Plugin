package com.gorkys.ppocrv5;

import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.nio.FloatBuffer;

final class FloatBufferPool {
    private ByteBuffer byteBuffer;
    private FloatBuffer floatBuffer;

    FloatBuffer acquire(int floatCount) {
        if (floatCount <= 0) {
            throw new IllegalArgumentException("floatCount must be > 0");
        }
        long byteCount = (long) floatCount * Float.BYTES;
        if (byteCount > Integer.MAX_VALUE) {
            throw new IllegalArgumentException("buffer is too large: " + floatCount);
        }
        if (byteBuffer == null || byteBuffer.capacity() < byteCount) {
            byteBuffer = ByteBuffer.allocateDirect((int) byteCount).order(ByteOrder.nativeOrder());
            floatBuffer = byteBuffer.asFloatBuffer();
        }
        floatBuffer.clear();
        floatBuffer.limit(floatCount);
        return floatBuffer;
    }
}

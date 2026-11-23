package com.xbutfly.ky317k.getbackres.render;

/** Rebase a draw without changing any vertex byte address or its index buffer. */
public final class QuadPhase {
    private QuadPhase() {
    }

    public static long byteShift(int baseVertex, int stride, long bufferLength) {
        if (baseVertex < 0 || stride <= 0 || bufferLength < 0) {
            throw new IllegalArgumentException("Invalid GUI vertex buffer range");
        }
        long shift = (long) (baseVertex & 3) * stride;
        if (shift > bufferLength) throw new IllegalArgumentException("GUI phase exceeds vertex buffer");
        return shift;
    }
}

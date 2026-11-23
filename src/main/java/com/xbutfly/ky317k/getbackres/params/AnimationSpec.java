package com.xbutfly.ky317k.getbackres.params;

/** Validated rectangular frame atlas. Time is in the pack's GameTime*24000 units. */
public record AnimationSpec(int frames, int columns, double interval, boolean pingPong,
                            Vec2 framePixels, Vec2 origin, int red, int blue) {
    public AnimationSpec {
        if (frames < 1 || frames > 4096 || columns < 1 || columns > 4096
                || !ParamValidation.inRange(interval, .01, 24000)
                || !ParamValidation.vector(framePixels, 1, 16384)
                || framePixels.x() != Math.rint(framePixels.x()) || framePixels.y() != Math.rint(framePixels.y())
                || !ParamValidation.vector(origin, 0, 1) || red < 1 || red > 255 || blue < 0 || blue > 255) {
            throw new IllegalArgumentException("Invalid grid animation parameters");
        }
    }

    public int rows() { return (frames + columns - 1) / columns; }

    public int frameAt(double time) {
        if (!Double.isFinite(time) || time < 0) throw new IllegalArgumentException("Invalid animation time");
        if (frames == 1) return 0;
        int steps = pingPong ? frames * 2 - 2 : frames;
        double progress = (time % (interval * steps)) / interval;
        int index = (int) Math.floor(progress);
        return Math.clamp(pingPong && index >= frames ? steps - index : index, 0, frames - 1);
    }

    public boolean atlasFits(int width, int height) {
        return width > 0 && height > 0
                && origin.x() * width + framePixels.x() * Math.min(columns, frames) <= width
                && origin.y() * height + framePixels.y() * rows() <= height;
    }

    public Vec2 uv(int frame, Vec2 corner, int width, int height) {
        if (frame < 0 || frame >= frames || !ParamValidation.vector(corner, 0, 1) || !atlasFits(width, height)) {
            throw new IllegalArgumentException("Frame or atlas outside bounds");
        }
        return new Vec2(origin.x() + (frame % columns + corner.x()) * framePixels.x() / width,
                origin.y() + (frame / columns + corner.y()) * framePixels.y() / height);
    }
}

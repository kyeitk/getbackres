package com.xbutfly.ky317k.getbackres.params;

import java.util.HashSet;
import java.util.List;
import java.util.Set;

/** Shared invariants for file, inline and generated parameters. */
public final class ParamValidation {
    private ParamValidation() {
    }

    public static boolean inRange(double value, double min, double max) {
        return Double.isFinite(value) && value >= min && value <= max;
    }

    public static boolean vector(Vec2 value, double min, double max) {
        return value != null && inRange(value.x(), min, max) && inRange(value.y(), min, max);
    }

    public static boolean vectors(Vec2[] values, double min, double max) {
        if (values == null || values.length != 4) {
            return false;
        }
        for (Vec2 value : values) {
            if (!vector(value, min, max)) {
                return false;
            }
        }
        return true;
    }

    public static boolean corners(Vec2[] values) {
        if (!vectors(values, 0, 1)) {
            return false;
        }
        Set<Integer> seen = new HashSet<>();
        for (Vec2 value : values) {
            if ((value.x() != 0 && value.x() != 1) || (value.y() != 0 && value.y() != 1)) {
                return false;
            }
            seen.add((int) value.x() * 2 + (int) value.y());
        }
        return seen.size() == 4;
    }

    public static double scalar(String name, double value, double min, double max,
                                double fallback, List<String> warnings) {
        if (inRange(value, min, max)) {
            return value;
        }
        warnings.add(name + " 必须为有限数值且位于 [" + min + ", " + max + "]，已用默认值 " + fallback);
        return fallback;
    }

    public static Vec2[] array(String name, Vec2[] values, Vec2[] fallback, List<String> warnings) {
        boolean valid = switch (name) {
            case "corners" -> corners(values);
            case "offsets" -> vectors(values, -256, 256);
            case "slots" -> vectors(values, -512, 512);
            default -> false;
        };
        if (valid) {
            return values;
        }
        warnings.add(name + " 数量、有限性、范围或四角唯一性不合法，已用默认值");
        return fallback;
    }

    public static Vec2 expansion(Vec2 value, Vec2 fallback, List<String> warnings) {
        if (vector(value, 0.0001, 512)) {
            return value;
        }
        warnings.add("expand 必须为 [0.0001,512] 内的有限向量，已用默认值 " + fallback.describe());
        return fallback;
    }

    public static void requireValid(Vec2[] corners, Vec2 expand, double uvScale, double margin,
                                    double zShift, Vec2[] offsets, Vec2[] slots, double slotSize) {
        if (!corners(corners) || !vector(expand, 0.0001, 512)
                || !inRange(uvScale, 0.00001, 4) || !inRange(margin, 0.00001, 8)
                || !inRange(zShift, 0, 100) || !vectors(offsets, -256, 256)
                || !vectors(slots, -512, 512) || !inRange(slotSize, 1, 64)) {
            throw new IllegalArgumentException("Invalid GUI extension parameters");
        }
    }
}

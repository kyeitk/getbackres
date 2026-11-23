package com.xbutfly.ky317k.getbackres.params;

import java.util.Locale;

/**
 * 一套扩展到 GUI 着色器里的参数。字段与 maino.glsl 里的量一一对应。
 */
public record ParamSet(
        Vec2[] corners,
        Vec2 expand,
        double uvScale,
        double margin,
        double zShift,
        Vec2[] offsets,
        Vec2[] slots,
        double slotSize) {

    public ParamSet {
        ParamValidation.requireValid(corners, expand, uvScale, margin, zShift, offsets, slots, slotSize);
        corners = corners.clone();
        offsets = offsets.clone();
        slots = slots.clone();
    }

    @Override
    public Vec2[] corners() {
        return corners.clone();
    }

    @Override
    public Vec2[] offsets() {
        return offsets.clone();
    }

    @Override
    public Vec2[] slots() {
        return slots.clone();
    }

    public static String num(double v) {
        if (!Double.isFinite(v)) {
            throw new IllegalArgumentException("Non-finite GLSL number");
        }
        return String.format(Locale.ROOT, "%.6f", v);
    }

    /** 只换绕序，其余参数不动。绕序适配层用完它之后返回新的一份。 */
    public ParamSet withCorners(Vec2[] newCorners) {
        return new ParamSet(newCorners, expand, uvScale, margin, zShift, offsets, slots, slotSize);
    }

    /** 甘城猫猫材质包 / maino 规则集的默认值，抽不到时兜底。 */
    public static ParamSet defaults() {
        return new ParamSet(
                new Vec2[]{new Vec2(0, 0), new Vec2(0, 1), new Vec2(1, 1), new Vec2(1, 0)},
                new Vec2(88, 93),
                0.6875,
                1.0,
                10.0,
                new Vec2[]{new Vec2(0, 0), new Vec2(-85, 48), new Vec2(0, 0), new Vec2(-2, -8)},
                new Vec2[]{new Vec2(49, 71), new Vec2(76, 71), new Vec2(49, -87), new Vec2(76, -87)},
                16.0);
    }

    /**
     * 生成前置到模板里的宏块。模板本体保持固定，参数全部走宏，
     * 这样出问题能一眼分清是模板错还是参数错。
     */
    public String macroBlock(boolean enable, boolean debugVisual, String vertexIdExpr) {
        StringBuilder sb = new StringBuilder(768);
        sb.append("// ==== getbackres 参数块（运行时生成，勿手改）====\n");
        define(sb, "GBR_ENABLE", enable ? "1" : "0");
        define(sb, "GBR_DEBUG_VIS", debugVisual ? "1" : "0");
        sb.append("#define GBR_VID ").append(vertexIdExpr).append('\n');
        define(sb, "GBR_UV_SCALE", num(uvScale));
        define(sb, "GBR_MARGIN", num(margin));
        define(sb, "GBR_Z_SHIFT", num(zShift));
        define(sb, "GBR_SLOT_SIZE", num(slotSize));
        define(sb, "GBR_EXPAND", expand.glsl());
        for (int i = 0; i < 4; i++) {
            define(sb, "GBR_C" + i, corners[i].glsl());
        }
        for (int i = 0; i < 4; i++) {
            define(sb, "GBR_O" + i, offsets[i].glsl());
        }
        for (int i = 0; i < 4; i++) {
            define(sb, "GBR_S" + i, slots[i].glsl());
        }
        sb.append("// ==== 参数块结束 ====\n");
        return sb.toString();
    }

    private static void define(StringBuilder sb, String key, String value) {
        sb.append("#define ").append(key).append(' ').append(value).append('\n');
    }

    public String describe() {
        StringBuilder sb = new StringBuilder(256);
        sb.append("expand=").append(expand.describe())
                .append(" uv_scale=").append(num(uvScale))
                .append(" margin=").append(num(margin))
                .append(" z_shift=").append(num(zShift))
                .append(" slot_size=").append(num(slotSize))
                .append(" corners=[");
        for (int i = 0; i < corners.length; i++) {
            if (i > 0) {
                sb.append(", ");
            }
            sb.append(corners[i].describe());
        }
        sb.append("] offsets=[");
        for (int i = 0; i < offsets.length; i++) {
            if (i > 0) {
                sb.append(", ");
            }
            sb.append(offsets[i].describe());
        }
        sb.append("] slots=[");
        for (int i = 0; i < slots.length; i++) {
            if (i > 0) {
                sb.append(", ");
            }
            sb.append(slots[i].describe());
        }
        sb.append(']');
        return sb.toString();
    }
}

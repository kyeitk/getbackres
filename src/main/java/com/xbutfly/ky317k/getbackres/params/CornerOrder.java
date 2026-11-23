package com.xbutfly.ky317k.getbackres.params;

import java.util.Locale;

/**
 * 绕序适配层。
 *
 * <p>一个方块的四个角在几何上是固定的四个位置，但「顶点序号 0/1/2/3 分别对应哪一个角」
 * 随 Minecraft 版本变化。包里 maino.glsl 写的那四个 vec2，表达的是它在目标版本下的对应关系：
 * 1.20.1 与 26.2 的 BlitRenderState 均按左上、左下、右下、右上提交。
 * 26.2 的共享缓冲 baseVertex 会改变顶点编号的相位，应在绘制时消除偏移，不能靠固定旋转补偿。
 *
 * <p>这一层做两件事：认出包里写的是哪一种，再按当前版本决定该用哪一种。
 * 自动模式采用已核对的顶点顺序，不根据版本大号猜测旋转。
 */
public final class CornerOrder {

    /** 标准循环：左上起点，逆时针一圈。包的原始写法就是它。 */
    private static final Vec2[] CYCLE = {
            new Vec2(0, 0), new Vec2(0, 1), new Vec2(1, 1), new Vec2(1, 0)
    };

    /** 1.20.1 时代（以及包里的原始写法）用的旋转量。 */
    public static final int ROTATION_LEGACY = 0;

    /** 保留旧 rotated 诊断选项；不再把它当成 26.2 的默认顺序。 */
    public static final int ROTATION_MODERN = 1;

    /** 判断出的是「顶点序相对标准循环转了几位」以及是否倒序。 */
    private record Shape(int rotation, boolean reversed) {
    }

    /** 适配结果。corners 就是最终要注入模板的那四个值。 */
    public record Adapted(Vec2[] corners, String note) {
    }

    private CornerOrder() {
    }

    /**
     * 当前版本应该用的旋转量。
     *
     * @param mcVersion Minecraft 版本串，例如 "26.2"、"1.21.4"
     * @param override  配置里的 corner_order：auto / legacy / rotated
     */
    public static int rotationFor(String mcVersion, String override) {
        String mode = override == null ? "auto" : override.trim().toLowerCase(Locale.ROOT);
        if ("legacy".equals(mode)) {
            return ROTATION_LEGACY;
        }
        if ("rotated".equals(mode)) {
            return ROTATION_MODERN;
        }
        return ROTATION_LEGACY;
    }

    public static Vec2[] target(int rotation) {
        return rotate(CYCLE, rotation);
    }

    /**
     * 把包里声明的顺序适配到当前版本。
     *
     * <p>三种情况：认得出且已经是当前顺序（原样用）、认得出但属于别的版本（换成当前顺序）、
     * 认不出（保持原样并提示，交给使用者判断）。
     */
    public static Adapted adapt(Vec2[] declared, int rotation) {
        Vec2[] target = target(rotation);
        if (declared == null || declared.length != 4) {
            return new Adapted(target, "corners 数量不是 4，按当前版本绕序（旋转 " + rotation + "）");
        }
        Shape shape = shapeOf(declared);
        if (shape == null) {
            return new Adapted(declared, "corners 不是标准四角循环，保持原样，未做绕序适配");
        }
        if (shape.reversed()) {
            return new Adapted(declared, "corners 是倒序绕序，无法判定意图，保持原样");
        }
        if (shape.rotation() == rotation) {
            return new Adapted(declared, "corners 已是当前绕序（旋转 " + rotation + "），无需适配");
        }
        return new Adapted(target, "绕序适配：包声明旋转 " + shape.rotation()
                + " → 当前版本旋转 " + rotation);
    }

    private static Shape shapeOf(Vec2[] declared) {
        Vec2[] reversedCycle = {CYCLE[0], CYCLE[3], CYCLE[2], CYCLE[1]};
        for (int k = 0; k < 4; k++) {
            if (same(declared, rotate(CYCLE, k))) {
                return new Shape(k, false);
            }
        }
        for (int k = 0; k < 4; k++) {
            if (same(declared, rotate(reversedCycle, k))) {
                return new Shape(k, true);
            }
        }
        return null;
    }

    private static Vec2[] rotate(Vec2[] source, int amount) {
        int n = source.length;
        int k = ((amount % n) + n) % n;
        Vec2[] out = new Vec2[n];
        for (int i = 0; i < n; i++) {
            out[i] = source[(i + k) % n];
        }
        return out;
    }

    private static boolean same(Vec2[] a, Vec2[] b) {
        for (int i = 0; i < a.length; i++) {
            if (Math.abs(a[i].x() - b[i].x()) > 1e-6 || Math.abs(a[i].y() - b[i].y()) > 1e-6) {
                return false;
            }
        }
        return true;
    }

    private static int majorOf(String version) {
        if (version == null) {
            return -1;
        }
        StringBuilder digits = new StringBuilder(4);
        for (int i = 0; i < version.length(); i++) {
            char c = version.charAt(i);
            if (Character.isDigit(c)) {
                digits.append(c);
            } else {
                break;
            }
        }
        if (digits.length() == 0) {
            return -1;
        }
        try {
            return Integer.parseInt(digits.toString());
        } catch (NumberFormatException e) {
            return -1;
        }
    }
}

package com.xbutfly.ky317k.getbackres.params;

import java.util.Locale;

/**
 * 参数用的二维向量。这里刻意不引用 Minecraft 的类，方便单元测试。
 */
public record Vec2(double x, double y) {

    public String glsl() {
        return "vec2(" + ParamSet.num(x) + ", " + ParamSet.num(y) + ")";
    }

    public String describe() {
        return String.format(Locale.ROOT, "(%s, %s)", ParamSet.num(x), ParamSet.num(y));
    }
}

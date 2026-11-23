package com.xbutfly.ky317k.getbackres.params;

import java.util.ArrayList;
import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** Extract only unambiguous supported literals, then apply shared parameter invariants. */
public final class ParamExtractor {
    public record Result(ParamSet params, List<String> warnings) {
        public Result {
            warnings = List.copyOf(warnings);
        }
    }

    private static final String NUMBER = "[+-]?(?:[0-9]+(?:\\.[0-9]*)?|\\.[0-9]+)(?:[eE][+-]?[0-9]+)?[fF]?";
    private static final Pattern LITERAL = Pattern.compile(NUMBER);
    private static final Pattern VEC2 = Pattern.compile(
            "vec2\\s*\\(\\s*(" + NUMBER + ")\\s*,\\s*(" + NUMBER + ")\\s*\\)");
    private static final Pattern CORNERS = arrayPattern("corners|CORNERS");
    private static final Pattern OFFSETS = arrayPattern("offsets|OFFSETS|MARK_OFFSET|markOffset");
    private static final Pattern EXPAND = Pattern.compile("\\bpos\\.xy\\s*\\+=\\s*([^;]+);");
    private static final Pattern EXPAND_VALUE = Pattern.compile(
            "\\(\\s*corner\\s*-\\s*0?\\.5\\s*\\)\\s*\\*\\s*2(?:\\.0*)?\\s*\\*\\s*(vec2\\s*\\([^;]*\\))");
    private static final Pattern UV_SCALE = Pattern.compile("\\bcorner\\s*\\*\\s*([^;]+);");
    private static final Pattern MARGIN = Pattern.compile("\\b(?:const\\s+)?float\\s+(?:margin|MARGIN)\\s*=\\s*([^;]+);");
    private static final Pattern Z_SHIFT = Pattern.compile("\\bpos\\.z\\s*-=\\s*([^;]+);");
    private static final Pattern SLOT_CALL = Pattern.compile("\\bposCheck\\s*\\(");
    private static final Pattern SLOT = Pattern.compile(
            "\\bposCheck\\s*\\(\\s*Position\\s*,\\s*screen\\s*,\\s*vec2\\s*\\(\\s*("
                    + NUMBER + ")\\s*,\\s*(" + NUMBER + ")\\s*\\)\\s*,\\s*(" + NUMBER + ")\\s*\\)");

    private ParamExtractor() {
    }

    private static Pattern arrayPattern(String names) {
        return Pattern.compile("\\b(?:const\\s+)?vec2\\s*(?:\\[\\s*4?\\s*\\])?\\s*(?:"
                + names + ")\\s*(?:\\[\\s*4?\\s*\\])?\\s*=\\s*vec2\\s*\\[\\s*4?\\s*\\]\\s*\\(([^;]*)\\)\\s*;");
    }

    public static Result extract(String rawSource) {
        GlslSource.View source = GlslSource.view(rawSource);
        List<String> warnings = new ArrayList<>();
        ParamSet d = ParamSet.defaults();
        Vec2[] corners = ParamValidation.array("corners",
                vectorList(unique(CORNERS, source.variables(), "corners", warnings)),
                d.corners(), warnings);
        Vec2[] offsets = ParamValidation.array("offsets",
                vectorList(unique(OFFSETS, source.variables(), "offsets", warnings)),
                d.offsets(), warnings);

        String expansion = expansionExpression(source.operations(), warnings);
        Vec2 expand = ParamValidation.expansion(expansion(expansion), d.expand(), warnings);
        double uvScale = scalar(UV_SCALE, source.operations(), "uv_scale", d.uvScale(), 0.00001, 4, warnings);
        double margin = scalar(MARGIN, source.margin(), "margin", d.margin(), 0.00001, 8, warnings);
        double zShift = scalar(Z_SHIFT, source.operations(), "z_shift", d.zShift(), 0, 100, warnings);

        List<Vec2> slots = new ArrayList<>();
        List<Double> sizes = new ArrayList<>();
        Matcher matcher = SLOT.matcher(source.operations());
        boolean valid = true;
        while (matcher.find()) {
            Vec2 position = new Vec2(parse(matcher.group(1)), parse(matcher.group(2)));
            double size = parse(matcher.group(3));
            valid &= ParamValidation.vector(position, -512, 512) && ParamValidation.inRange(size, 1, 64);
            slots.add(position);
            sizes.add(size);
        }
        long calls = SLOT_CALL.matcher(source.operations()).results().count();
        valid &= calls == 4 && slots.size() == 4;
        if (valid) {
            double size = sizes.get(0);
            valid = sizes.stream().allMatch(other -> Double.compare(other, size) == 0);
        }
        Vec2[] finalSlots = d.slots();
        double slotSize = d.slotSize();
        if (valid) {
            finalSlots = slots.toArray(Vec2[]::new);
            slotSize = sizes.get(0);
        } else {
            warnings.add("slots 必须恰好 4 组有效调用且尺寸一致，slots 与 slot_size 已整体回退默认值");
        }
        return new Result(new ParamSet(corners, expand, uvScale, margin, zShift,
                offsets, finalSlots, slotSize), warnings);
    }

    private static double scalar(Pattern pattern, String source, String name, double fallback,
                                  double min, double max, List<String> warnings) {
        String expression = unique(pattern, source, name, warnings);
        if (expression == null || !LITERAL.matcher(expression.trim()).matches()) {
            warnings.add(name + " 不是唯一的完整数值常量，已用默认值 " + fallback);
            return fallback;
        }
        return ParamValidation.scalar(name, parse(expression.trim()), min, max, fallback, warnings);
    }

    private static String unique(Pattern pattern, String source, String name, List<String> warnings) {
        Matcher matcher = pattern.matcher(source);
        if (!matcher.find()) {
            warnings.add(name + " 未找到受支持的声明");
            return null;
        }
        String result = matcher.group(1);
        if (matcher.find()) {
            warnings.add(name + " 存在多个候选声明，拒绝猜测并使用默认值");
            return null;
        }
        return result;
    }

    private static String expansionExpression(String source, List<String> warnings) {
        Matcher statements = EXPAND.matcher(source);
        String candidate = null;
        Pattern corner = Pattern.compile("\\bcorner\\b");
        while (statements.find()) {
            String expression = statements.group(1);
            if (!corner.matcher(expression).find()) continue;
            if (candidate != null) {
                warnings.add("expand 存在多个角扩展候选，已用默认值");
                return null;
            }
            candidate = expression;
        }
        if (candidate == null) warnings.add("expand 未找到角扩展声明，已用默认值");
        return candidate;
    }

    private static Vec2 expansion(String expression) {
        if (expression == null) return null;
        String value = expression.trim();
        // Remove only parentheses enclosing the whole expression, not arbitrary punctuation.
        while (value.startsWith("(")) {
            int depth = 0;
            int closing = -1;
            for (int i = 0; i < value.length(); i++) {
                if (value.charAt(i) == '(') depth++;
                if (value.charAt(i) == ')' && --depth == 0) {
                    closing = i;
                    break;
                }
            }
            if (closing != value.length() - 1) break;
            value = value.substring(1, value.length() - 1).trim();
        }
        Matcher match = EXPAND_VALUE.matcher(value);
        return match.matches() ? pair(match.group(1)) : null;
    }

    private static Vec2 pair(String expression) {
        if (expression == null) return null;
        Matcher matcher = VEC2.matcher(expression.trim());
        return matcher.matches() ? new Vec2(parse(matcher.group(1)), parse(matcher.group(2))) : null;
    }

    private static Vec2[] vectorList(String expression) {
        if (expression == null) return null;
        List<Vec2> vectors = new ArrayList<>();
        Matcher matcher = VEC2.matcher(expression);
        int position = 0;
        while (position < expression.length()) {
            while (position < expression.length() && Character.isWhitespace(expression.charAt(position))) position++;
            matcher.region(position, expression.length());
            if (!matcher.lookingAt()) return null;
            vectors.add(new Vec2(parse(matcher.group(1)), parse(matcher.group(2))));
            position = matcher.end();
            while (position < expression.length() && Character.isWhitespace(expression.charAt(position))) position++;
            if (position == expression.length()) break;
            if (expression.charAt(position++) != ',') return null;
            if (expression.substring(position).isBlank()) return null;
        }
        return vectors.toArray(Vec2[]::new);
    }

    /** Comments become whitespace; preserve newlines and token boundaries. */
    static String stripComments(String source) {
        StringBuilder result = new StringBuilder(source.length());
        int i = 0;
        while (i < source.length()) {
            if (source.startsWith("//", i)) {
                result.append(' ');
                while (i < source.length() && source.charAt(i) != '\n') i++;
            } else if (source.startsWith("/*", i)) {
                result.append(' ');
                i += 2;
                while (i < source.length() && !source.startsWith("*/", i)) {
                    if (source.charAt(i) == '\n' || source.charAt(i) == '\r') result.append(source.charAt(i));
                    i++;
                }
                if (i >= source.length()) throw new IllegalArgumentException("Unclosed GLSL comment");
                i += 2;
            } else {
                result.append(source.charAt(i++));
            }
        }
        return result.toString();
    }

    private static double parse(String value) {
        String normalized = value.replaceFirst("[fF]$", "");
        try {
            return Double.parseDouble(normalized);
        } catch (NumberFormatException e) {
            return Double.NaN;
        }
    }
}

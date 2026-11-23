package com.xbutfly.ky317k.getbackres.params;

import java.util.HashSet;
import java.util.List;

/** Optional, bounded extension to the original four-offset static protocol. */
public record GuiProgram(ParamSet params, List<Rule> rules, List<Vec2> offsets,
                         List<Move> moves, AnimationSpec animation) {
    public record Rule(int red, Vec2 expand, Vec2 uvScale) {
        public Rule {
            if (red < 1 || red > 255 || !ParamValidation.vector(expand, 0, 512)
                    || !ParamValidation.vector(uvScale, .00001, 4)) throw new IllegalArgumentException("Invalid GUI rule");
        }
    }
    public record Move(Vec2 offset, double size, double scale, Vec2 subtract) {
        public Move {
            if (!ParamValidation.vector(offset, -512, 512) || !ParamValidation.inRange(size, 1, 512)
                    || !ParamValidation.inRange(scale, 0, 64) || !ParamValidation.vector(subtract, -256, 256)) {
                throw new IllegalArgumentException("Invalid transparent GUI move");
            }
        }
    }
    public GuiProgram {
        if (params == null || rules == null || offsets == null || moves == null) throw new IllegalArgumentException("Missing GUI program");
        rules = List.copyOf(rules); offsets = List.copyOf(offsets); moves = List.copyOf(moves);
        if (rules.size() > 16 || offsets.size() > 16 || moves.size() > 8) throw new IllegalArgumentException("GUI program too large");
        var ids = new HashSet<Integer>();
        for (Rule rule : rules) if (!ids.add(rule.red())) throw new IllegalArgumentException("Duplicate GUI marker rule");
        for (Vec2 offset : offsets) if (!ParamValidation.vector(offset, -256, 256)) throw new IllegalArgumentException("Invalid GUI offset");
        if (animation != null && (offsets.isEmpty() || !ids.contains(animation.red()))) {
            throw new IllegalArgumentException("Animation requires a matching geometry rule");
        }
        if (animation == null && (!rules.isEmpty() || !offsets.isEmpty() || !moves.isEmpty())) {
            throw new IllegalArgumentException("Static programs use only base parameters");
        }
    }
    public static GuiProgram staticProgram(ParamSet params) { return new GuiProgram(params, List.of(), List.of(), List.of(), null); }
    public GuiProgram withParams(ParamSet replacement) { return new GuiProgram(replacement, rules, offsets, moves, animation); }
    public String describe() {
        return animation == null ? "static" : "grid frames=" + animation.frames() + " columns=" + animation.columns()
                + " interval=" + animation.interval() + " pingPong=" + animation.pingPong()
                + " framePixels=" + animation.framePixels() + " rules=" + rules.size() + " offsets=" + offsets.size();
    }
}

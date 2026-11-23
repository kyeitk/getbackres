package com.xbutfly.ky317k.getbackres.params;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import java.util.ArrayList;
import java.util.List;

/** Invalid inline fields fall back independently and always produce a diagnostic. */
public final class InlineParams {
    private InlineParams() {
    }

    public static ParamExtractor.Result fromJson(JsonObject json) {
        List<String> warnings = new ArrayList<>();
        ParamSet d = ParamSet.defaults();
        Vec2[] corners = array(json, "corners", d.corners(), warnings);
        Vec2[] offsets = array(json, "offsets", d.offsets(), warnings);
        Vec2[] slots = array(json, "slots", d.slots(), warnings);
        Vec2 expand = d.expand();
        if (json.has("expand")) {
            try {
                expand = ParamValidation.expansion(pair(json.get("expand")), d.expand(), warnings);
            } catch (IllegalArgumentException | UnsupportedOperationException | IllegalStateException e) {
                warnings.add("expand 格式不合法，已用默认值 " + d.expand().describe());
            }
        }
        return new ParamExtractor.Result(new ParamSet(corners, expand,
                number(json, "uv_scale", d.uvScale(), 0.00001, 4, warnings),
                number(json, "margin", d.margin(), 0.00001, 8, warnings),
                number(json, "z_shift", d.zShift(), 0, 100, warnings), offsets, slots,
                number(json, "slot_size", d.slotSize(), 1, 64, warnings)), warnings);
    }

    private static Vec2[] array(JsonObject json, String key, Vec2[] fallback, List<String> warnings) {
        if (!json.has(key)) {
            return fallback;
        }
        try {
            JsonElement element = json.get(key);
            if (!element.isJsonArray() || element.getAsJsonArray().size() != 4) {
                throw new IllegalArgumentException("Expected four vectors");
            }
            Vec2[] values = new Vec2[4];
            for (int i = 0; i < 4; i++) {
                values[i] = pair(element.getAsJsonArray().get(i));
            }
            return ParamValidation.array(key, values, fallback, warnings);
        } catch (IllegalArgumentException | UnsupportedOperationException | IllegalStateException e) {
            warnings.add(key + " 向量格式不合法，已用默认值");
            return fallback;
        }
    }

    private static Vec2 pair(JsonElement element) {
        if (!element.isJsonArray() || element.getAsJsonArray().size() != 2) {
            throw new IllegalArgumentException("Expected a numeric pair");
        }
        JsonArray values = element.getAsJsonArray();
        return new Vec2(numeric(values.get(0)), numeric(values.get(1)));
    }

    private static double numeric(JsonElement element) {
        if (!element.isJsonPrimitive() || !element.getAsJsonPrimitive().isNumber()) {
            throw new IllegalArgumentException("Expected a JSON number");
        }
        return element.getAsDouble();
    }

    private static double number(JsonObject json, String key, double fallback,
                                 double min, double max, List<String> warnings) {
        if (!json.has(key)) {
            return fallback;
        }
        try {
            return ParamValidation.scalar(key, numeric(json.get(key)), min, max, fallback, warnings);
        } catch (IllegalArgumentException | UnsupportedOperationException | IllegalStateException e) {
            warnings.add(key + " 不是 JSON 数值，已用默认值 " + fallback);
            return fallback;
        }
    }
}

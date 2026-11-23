package com.xbutfly.ky317k.getbackres.marker;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

public record Marker(int schema, String mode, String params, String paramsFile,
                     List<String> targets, String label, JsonObject inline, String packId, boolean inferred) {
    public static final String MODE = "maino/1";
    public static final String TARGET = "minecraft:core/position_tex_color";
    public static final String PARAMS_FILE = "minecraft:shaders/include/maino.glsl";

    public Marker {
        if (schema != 1 || !MODE.equals(mode)
                || !List.of("auto", "inline", "none").contains(params)) {
            throw new IllegalArgumentException("Unsupported schema, mode or params");
        }
        if (targets == null || targets.isEmpty() || targets.stream().anyMatch(t ->
                t == null || t.trim().endsWith(".fsh") || !TARGET.equals(normalizeShaderPath(t)))) {
            throw new IllegalArgumentException("Only " + TARGET + " vertex shader is supported");
        }
        paramsFile = ResourceIds.resource(paramsFile);
        if (paramsFile.isEmpty() || !paramsFile.endsWith(".glsl")) {
            throw new IllegalArgumentException("Invalid params_file Identifier");
        }
        targets = List.of(TARGET);
    }

    public static Marker fromJson(JsonObject json, String packId) {
        int schema = 1;
        if (json.has("schema")) {
            JsonElement value = json.get("schema");
            if (!value.isJsonPrimitive() || !value.getAsJsonPrimitive().isNumber()) {
                throw new IllegalArgumentException("schema must be an integer");
            }
            try {
                schema = value.getAsBigDecimal().intValueExact();
            } catch (ArithmeticException e) {
                throw new IllegalArgumentException("schema must be an integer", e);
            }
        }
        String mode = string(json, "mode", null);
        String params = string(json, "params", "auto").toLowerCase(Locale.ROOT);
        String file = string(json, "params_file", PARAMS_FILE);
        if (!file.contains(":")) {
            file = "minecraft:" + file;
        }
        List<String> targets = new ArrayList<>();
        if (!json.has("targets")) {
            targets.add(TARGET);
        } else {
            if (!json.get("targets").isJsonArray()) {
                throw new IllegalArgumentException("targets must be an array");
            }
            for (JsonElement element : json.getAsJsonArray("targets")) {
                if (!element.isJsonPrimitive() || !element.getAsJsonPrimitive().isString()) {
                    throw new IllegalArgumentException("Each target must be a string");
                }
                targets.add(element.getAsString());
            }
        }
        JsonObject inline = null;
        if (json.has("params_inline")) {
            if (!json.get("params_inline").isJsonObject()) {
                throw new IllegalArgumentException("params_inline must be an object");
            }
            inline = json.getAsJsonObject("params_inline");
        }
        if ("inline".equals(params) && inline == null) {
            throw new IllegalArgumentException("params=inline requires params_inline");
        }
        return new Marker(schema, mode, params, file, targets, string(json, "label", packId),
                inline, packId, false);
    }

    private static String string(JsonObject json, String key, String fallback) {
        if (!json.has(key)) {
            return fallback;
        }
        JsonElement value = json.get(key);
        if (!value.isJsonPrimitive() || !value.getAsJsonPrimitive().isString()) {
            throw new IllegalArgumentException(key + " must be a string");
        }
        return value.getAsString().trim();
    }

    public boolean usesInlineParams() {
        return "inline".equals(params);
    }

    public boolean usesFileParams() {
        return "auto".equals(params);
    }

    public boolean targets(String shaderId) {
        return targets.contains(normalizeShaderPath(shaderId));
    }

    /** Preserve explicit namespaces; normalize only the source directory and suffix. */
    public static String normalizeShaderPath(String raw) {
        return ResourceIds.shader(raw);
    }
}

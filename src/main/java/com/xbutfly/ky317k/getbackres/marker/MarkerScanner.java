package com.xbutfly.ky317k.getbackres.marker;

import com.google.gson.JsonElement;
import com.google.gson.JsonParser;
import com.xbutfly.ky317k.getbackres.Getbackres;
import com.xbutfly.ky317k.getbackres.io.TextInput;
import java.io.BufferedReader;
import java.util.Collections;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import net.minecraft.resources.Identifier;
import net.minecraft.server.packs.resources.Resource;
import net.minecraft.server.packs.resources.ResourceManager;

/** Explicit rejection suppresses signature inference for the same exact source pack. */
public final class MarkerScanner {
    private static final Identifier MARKER =
            Identifier.fromNamespaceAndPath("xbutfly", "legacy_gui_ext.json");
    private static final Identifier MAINO =
            Identifier.fromNamespaceAndPath("minecraft", "shaders/include/maino.glsl");

    private MarkerScanner() {
    }

    public static Map<String, Marker> scan(ResourceManager manager) {
        Map<String, Marker> result = new LinkedHashMap<>();
        Set<String> explicitPacks = new HashSet<>();
        for (Resource resource : manager.getResourceStack(MARKER)) {
            explicitPacks.add(resource.sourcePackId());
            try (BufferedReader reader = resource.openAsReader()) {
                JsonElement element = new JsonParser().parse(TextInput.json(reader));
                if (!element.isJsonObject()) {
                    throw new IllegalArgumentException("Marker must be an object");
                }
                Marker marker = Marker.fromJson(element.getAsJsonObject(), resource.sourcePackId());
                result.put(marker.packId(), marker);
            } catch (Exception e) {
                result.remove(resource.sourcePackId());
                Getbackres.LOG.warn("[getbackres] 拒绝显式标记（{}），不再签名推断：{}",
                        resource.sourcePackId(), e.toString());
            }
        }
        for (Resource resource : manager.getResourceStack(MAINO)) {
            String packId = resource.sourcePackId();
            if (!explicitPacks.contains(packId) && looksLikeMaino(resource)) {
                result.put(packId, new Marker(1, Marker.MODE, "auto", Marker.PARAMS_FILE,
                        List.of(Marker.TARGET), "推断：" + packId, null, packId, true));
                Getbackres.LOG.info("[getbackres] 包 {} 命中签名兜底，建议补充显式标记", packId);
            }
        }
        return Collections.unmodifiableMap(result);
    }

    private static boolean looksLikeMaino(Resource resource) {
        try (BufferedReader reader = resource.openAsReader()) {
            char[] prefix = new char[8192];
            int length = 0;
            int count;
            while (length < prefix.length && (count = reader.read(prefix, length, prefix.length - length)) != -1) {
                length += count;
            }
            return new String(prefix, 0, length).lines().limit(40)
                    .anyMatch(line -> line.contains("Shrimpsnail") || line.contains("XB昙蝶"));
        } catch (Exception e) {
            Getbackres.LOG.warn("[getbackres] 无法读取签名文件（{}）：{}",
                    resource.sourcePackId(), e.toString());
        }
        return false;
    }
}

package com.xbutfly.ky317k.getbackres.runtime;

import com.xbutfly.ky317k.getbackres.Getbackres;
import com.xbutfly.ky317k.getbackres.io.TextInput;
import com.xbutfly.ky317k.getbackres.config.GbrConfig;
import com.xbutfly.ky317k.getbackres.marker.Marker;
import com.xbutfly.ky317k.getbackres.marker.MarkerScanner;
import com.xbutfly.ky317k.getbackres.marker.MarkerSelection;
import com.xbutfly.ky317k.getbackres.params.CornerOrder;
import com.xbutfly.ky317k.getbackres.params.InlineParams;
import com.xbutfly.ky317k.getbackres.params.ParamExtractor;
import com.xbutfly.ky317k.getbackres.params.ParamSet;
import com.xbutfly.ky317k.getbackres.params.GuiProgram;
import com.xbutfly.ky317k.getbackres.params.ProgramExtractor;
import com.xbutfly.ky317k.getbackres.params.FragmentCompat;
import com.xbutfly.ky317k.getbackres.template.TemplateRenderer;
import java.io.BufferedReader;
import java.io.IOException;
import java.io.StringReader;
import java.util.Arrays;
import java.util.HashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.resources.Identifier;
import net.minecraft.server.packs.resources.Resource;
import net.minecraft.server.packs.resources.ResourceManager;

/** Each synchronous prepare has its own manager, markers and caches on its worker thread. */
public final class LegacyState {
    private static volatile boolean templateApplied;
    public static void appliedSource(String source) {
        templateApplied=source!=null&&source.contains("#define GBR_DRAW_LOCAL_QUADS 1");
    }
    public static boolean templateApplied() { return templateApplied; }
    private static final ThreadLocal<ReloadSession> RELOAD = new ThreadLocal<>();
    private static final ThreadLocal<Identifier> CURRENT_LOCATION = new ThreadLocal<>();
    private static final List<String> PARAM_FILES = List.of(
            "minecraft:shaders/include/maino26.glsl", Marker.PARAMS_FILE);

    private record ReloadSession(ResourceManager manager, Map<String, Marker> markers,
                                 String version, Map<String, GuiProgram> params, Map<String, String> sources) {
    }

    private LegacyState() {
    }

    public static void beginReload(ResourceManager manager) {
        endReload();
        if (!GbrConfig.enabled()) {
            return;
        }
        String version = FabricLoader.getInstance().getModContainer("minecraft")
                .map(c -> c.getMetadata().getVersion().getFriendlyString()).orElse("unknown");
        try {
            Map<String, Marker> markers = MarkerScanner.scan(manager);
            RELOAD.set(new ReloadSession(manager, markers, version, new HashMap<>(), new HashMap<>()));
            Getbackres.LOG.info("[getbackres] 发现 {} 个标记包（MC {}）", markers.size(), version);
        } catch (RuntimeException e) {
            Getbackres.LOG.warn("[getbackres] 标记扫描失败，本次不接管 shader", e);
        }
    }

    public static void endReload() {
        RELOAD.remove();
        CURRENT_LOCATION.remove();
    }

    public static void noteShader(Identifier location) {
        CURRENT_LOCATION.set(location);
    }

    public static void endShader() {
        CURRENT_LOCATION.remove();
    }

    /** Open only the reader that the caller will own; no original stream is abandoned. */
    public static BufferedReader openShader(Resource resource) throws IOException {
        String replacement = replacementFor(resource);
        return replacement == null ? resource.openAsReader()
                : new BufferedReader(new StringReader(replacement));
    }

    /** This protects source preparation, not subsequent GPU compilation or rendering. */
    private static String replacementFor(Resource resource) {
        ReloadSession session = RELOAD.get();
        Identifier location = CURRENT_LOCATION.get();
        if (session == null || location == null || !GbrConfig.enabled()
                || !"minecraft".equals(location.getNamespace())
                || !(location.getPath().endsWith(".vsh") || location.getPath().endsWith(".fsh"))) {
            return null;
        }
        boolean fragment=location.getPath().endsWith(".fsh");
        String shaderId = Marker.normalizeShaderPath(fragment
                ? location.toString().substring(0,location.toString().length()-4)+".vsh" : location.toString());
        if (!Marker.TARGET.equals(shaderId)) {
            return null;
        }
        Marker marker = MarkerSelection.select(session.markers(), resource.sourcePackId(), shaderId);
        if (marker == null) {
            if ("vanilla".equals(resource.sourcePackId()) && session.markers().size() > 1) {
                Getbackres.LOG.warn("[getbackres] 多个标记包声明同一目标，无法确定 vanilla 回退归属，跳过接管");
            }
            return null;
        }
        try {
            GuiProgram program = session.params().computeIfAbsent(marker.packId(),
                    id -> adaptCorners(marker, resolveParams(session, marker), session.version()));
            ParamSet params = program.params();
            if (GbrConfig.dryRun()) {
                Getbackres.LOG.info("[getbackres][dry_run] {} shaderPack={} markerPack={} | {}",
                        shaderId, resource.sourcePackId(), marker.packId(), params.describe());
                return null;
            }
            if (fragment) {
                try (var reader=resource.openAsReader()) {
                    String converted=FragmentCompat.adapt(TextInput.read(reader,TextInput.PARAM_LIMIT));
                    if(converted!=null)Getbackres.LOG.info("[getbackres] 已适配同包旧片元接口：{}",marker.packId());
                    return converted;
                } catch(IOException error) {
                    throw new IllegalArgumentException("Cannot read fragment source",error);
                }
            }
            String source = session.sources().computeIfAbsent(marker.packId(),
                    id -> TemplateRenderer.render(program, true, GbrConfig.debugVisual()));
            Getbackres.LOG.info("[getbackres] 接管 {} shaderPack={} markerPack={} | {}",
                    shaderId, resource.sourcePackId(), marker.packId(), params.describe());
            Getbackres.LOG.info("[getbackres] GUI program {}: {}", marker.packId(), program.describe());
            return source;
        } catch (RuntimeException e) {
            Getbackres.LOG.warn("[getbackres] 参数或模板准备失败，保留原始 shader（{}）", marker.packId(), e);
            return null;
        }
    }

    private static GuiProgram adaptCorners(Marker marker, GuiProgram program, String version) {
        ParamSet params = program.params();
        int rotation = CornerOrder.rotationFor(version, GbrConfig.cornerOrder());
        CornerOrder.Adapted adapted = CornerOrder.adapt(params.corners(), rotation);
        boolean changed = !Arrays.equals(adapted.corners(), params.corners());
        if (changed || GbrConfig.verbose() || adapted.note().contains("保持原样")) {
            Getbackres.LOG.info("[getbackres] {} 绕序：{}", marker.packId(), adapted.note());
        }
        return changed ? program.withParams(params.withCorners(adapted.corners())) : program;
    }

    private static GuiProgram resolveParams(ReloadSession session, Marker marker) {
        if (marker.usesInlineParams()) {
            return GuiProgram.staticProgram(checked(marker, InlineParams.fromJson(marker.inline())));
        }
        if (!marker.usesFileParams()) {
            return GuiProgram.staticProgram(ParamSet.defaults());
        }
        LinkedHashSet<String> candidates = new LinkedHashSet<>();
        candidates.add(marker.paramsFile());
        candidates.addAll(PARAM_FILES);
        for (String candidate : candidates) {
            String text = readParamsFile(session.manager(), marker.packId(), candidate);
            if (text != null) {
                Getbackres.LOG.info("[getbackres] 参数来源 pack={} file={}", marker.packId(), candidate);
                var result = ProgramExtractor.extract(text);
                for (String warning : result.warnings()) Getbackres.LOG.warn("[getbackres] {} 抽参提示：{}", marker.packId(), warning);
                return result.program();
            }
        }
        Getbackres.LOG.warn("[getbackres] {} 本包参数文件均不可读，使用规则集默认参数", marker.packId());
        return GuiProgram.staticProgram(ParamSet.defaults());
    }

    private static ParamSet checked(Marker marker, ParamExtractor.Result result) {
        for (String warning : result.warnings()) {
            Getbackres.LOG.warn("[getbackres] {} 抽参提示：{}", marker.packId(), warning);
        }
        return result.params();
    }

    private static String readParamsFile(ResourceManager manager, String packId, String rawId) {
        Identifier id = Identifier.tryParse(rawId);
        if (id == null) {
            return null;
        }
        Resource own = null;
        for (Resource resource : manager.getResourceStack(id)) {
            if (packId.equals(resource.sourcePackId())) {
                if (own != null) {
                    throw new IllegalArgumentException("Ambiguous parameter resource: " + packId + " " + rawId);
                }
                own = resource;
            }
        }
        if (own == null) {
            return null;
        }
        try (BufferedReader reader = own.openAsReader()) {
            return TextInput.read(reader, TextInput.PARAM_LIMIT);
        } catch (IOException e) {
            Getbackres.LOG.warn("[getbackres] 无法读取本包参数 pack={} file={}：{}", packId, rawId, e.toString());
            return null;
        }
    }
}

package com.xbutfly.ky317k.getbackres.config;

import com.xbutfly.ky317k.getbackres.Getbackres;
import java.io.IOException;
import java.io.Reader;
import java.io.Writer;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Properties;
import net.fabricmc.loader.api.FabricLoader;

/**
 * 极简配置。开关与绕序设置，写在 config/getbackres.properties。
 */
public final class GbrConfig {

    private static boolean enabled = true;
    private static boolean dryRun = false;
    private static boolean debugVisual = false;
    private static boolean verbose = false;
    private static String cornerOrder = "auto";

    private GbrConfig() {
    }

    public static void load() {
        Path path = FabricLoader.getInstance().getConfigDir().resolve("getbackres.properties");
        Properties props = new Properties();

        if (Files.exists(path)) {
            try (Reader reader = Files.newBufferedReader(path, StandardCharsets.UTF_8)) {
                props.load(reader);
            } catch (IOException | IllegalArgumentException e) {
                props.clear();
                Getbackres.LOG.warn("[getbackres] 读取配置失败，使用完整默认值（{}）：{}", path, e.toString());
            }
        } else {
            writeDefault(path);
        }

        enabled = bool(props, "enable_legacy_gui_ext", true);
        dryRun = bool(props, "dry_run", false);
        debugVisual = bool(props, "debug_visual", false);
        verbose = bool(props, "verbose", false);
        cornerOrder = str(props, "corner_order", "auto");
        if (!java.util.Set.of("auto", "legacy", "rotated").contains(cornerOrder)) {
            Getbackres.LOG.warn("[getbackres] corner_order={} 无效，使用 auto", cornerOrder);
            cornerOrder = "auto";
        }
    }

    private static void writeDefault(Path path) {
        try {
            if (path.getParent() != null) {
                Files.createDirectories(path.getParent());
            }
            Properties props = new Properties();
            props.setProperty("enable_legacy_gui_ext", "true");
            props.setProperty("dry_run", "false");
            props.setProperty("debug_visual", "false");
            props.setProperty("verbose", "false");
            props.setProperty("corner_order", "auto");
            props.setProperty("comment.corner_order",
                    "auto/legacy 使用已核对的四角顺序，rotated 是旧旋转诊断选项。只在排查时手改");
            props.setProperty("comment.enable_legacy_gui_ext",
                    "总开关：命中标记包时，用 mod 内置模板顶替它的 GUI 扩展着色器");
            props.setProperty("comment.dry_run",
                    "只识别与抽参，写日志、不注入。排查问题时打开");
            props.setProperty("comment.debug_visual",
                    "把 gl_VertexID % 4 的四个相位画成不同亮度，用来验证顶点序号是否对齐");
            props.setProperty("comment.verbose", "把每个被接管的 shader 与抽到的参数详细打出来");
            try (Writer writer = Files.newBufferedWriter(path, StandardCharsets.UTF_8)) {
                props.store(writer, "getbackres config");
            }
        } catch (IOException e) {
            Getbackres.LOG.warn("[getbackres] 写出默认配置失败：{}", e.toString());
        }
    }

    private static boolean bool(Properties props, String key, boolean fallback) {
        String raw = props.getProperty(key);
        if (raw == null) {
            return fallback;
        }
        String value = raw.trim();
        if ("true".equalsIgnoreCase(value) || "false".equalsIgnoreCase(value)) {
            return Boolean.parseBoolean(value);
        }
        Getbackres.LOG.warn("[getbackres] {}={} 不是 true/false，使用默认值 {}", key, raw, fallback);
        return fallback;
    }

    private static String str(Properties props, String key, String fallback) {
        String raw = props.getProperty(key);
        return raw == null || raw.trim().isEmpty() ? fallback : raw.trim().toLowerCase(java.util.Locale.ROOT);
    }

    public static boolean enabled() {
        return enabled;
    }

    public static boolean dryRun() {
        return dryRun;
    }

    public static boolean debugVisual() {
        return debugVisual;
    }

    public static boolean verbose() {
        return verbose;
    }

    /** auto / legacy / rotated。见 comment.corner_order。 */
    public static String cornerOrder() {
        return cornerOrder;
    }
}

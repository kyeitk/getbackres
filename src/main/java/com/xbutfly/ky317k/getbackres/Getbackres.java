package com.xbutfly.ky317k.getbackres;

import com.xbutfly.ky317k.getbackres.config.GbrConfig;
import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.loader.api.FabricLoader;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * getbackres 入口。
 *
 * <p>这个 mod 做三件事：识别带扩展标记的资源包、在这些包上把 GUI 扩展着色器换成
 * mod 内置的合规版本、从包里抽取参数填进模板。它不改渲染栈，也不翻译旧语法。
 */
public final class Getbackres implements ClientModInitializer {

    public static final String MOD_ID = "getbackres";
    public static final Logger LOG = LoggerFactory.getLogger(MOD_ID);

    @Override
    public void onInitializeClient() {
        GbrConfig.load();
        String version = FabricLoader.getInstance().getModContainer(MOD_ID)
                .map(c -> c.getMetadata().getVersion().getFriendlyString()).orElse("unknown");
        LOG.info("[getbackres] v{} 已加载 | enable={} dry_run={} debug_vis={} verbose={} corner_order={}",
                version, GbrConfig.enabled(), GbrConfig.dryRun(), GbrConfig.debugVisual(),
                GbrConfig.verbose(), GbrConfig.cornerOrder());
    }
}

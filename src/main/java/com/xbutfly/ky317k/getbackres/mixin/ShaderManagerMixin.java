package com.xbutfly.ky317k.getbackres.mixin;

import com.google.common.collect.ImmutableMap;
import com.mojang.blaze3d.shaders.ShaderType;
import com.xbutfly.ky317k.getbackres.runtime.LegacyState;
import java.io.BufferedReader;
import java.io.IOException;
import java.util.Map;
import net.minecraft.client.renderer.ShaderManager;
import net.minecraft.resources.Identifier;
import net.minecraft.server.packs.resources.Resource;
import net.minecraft.server.packs.resources.ResourceManager;
import net.minecraft.util.profiling.ProfilerFiller;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.Redirect;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * 注入点 I2：拦住 ShaderManager 读取 shader 源码的那一步。
 *
 * <p>选这里而不是去动 ImmutableMap.Builder 的输出，是因为在 loadShader 里
 * 只有一处 openAsReader 调用，改它的返回值就能整体替换源码，
 * 完全避开 package-private 的 ShaderSourceKey 和一串泛型。
 */
@Mixin(ShaderManager.class)
public class ShaderManagerMixin {

    private static final String PREPARE_DESC =
            "prepare(Lnet/minecraft/server/packs/resources/ResourceManager;"
                    + "Lnet/minecraft/util/profiling/ProfilerFiller;)"
                    + "Lnet/minecraft/client/renderer/ShaderManager$Configs;";

    private static final String LOAD_SHADER_DESC =
            "loadShader(Lnet/minecraft/resources/Identifier;"
                    + "Lnet/minecraft/server/packs/resources/Resource;"
                    + "Lcom/mojang/blaze3d/shaders/ShaderType;"
                    + "Ljava/util/Map;"
                    + "Lcom/google/common/collect/ImmutableMap$Builder;)V";

    @Inject(method = PREPARE_DESC, at = @At("HEAD"))
    private void getbackres$beginReload(ResourceManager manager, ProfilerFiller profiler,
                                        CallbackInfoReturnable<?> cir) {
        LegacyState.beginReload(manager);
    }

    @Inject(method = LOAD_SHADER_DESC, at = @At("HEAD"))
    private static void getbackres$noteShader(Identifier location, Resource resource, ShaderType type,
                                              Map<Identifier, Resource> files,
                                              ImmutableMap.Builder<?, ?> output,
                                              CallbackInfo ci) {
        LegacyState.noteShader(location);
    }

    @Inject(method = PREPARE_DESC, at = @At("RETURN"))
    private void getbackres$endReload(ResourceManager manager, ProfilerFiller profiler,
                                      CallbackInfoReturnable<?> cir) {
        LegacyState.endReload();
    }

    @Inject(method = LOAD_SHADER_DESC, at = @At("RETURN"))
    private static void getbackres$endShader(Identifier location, Resource resource, ShaderType type,
                                            Map<Identifier, Resource> files,
                                            ImmutableMap.Builder<?, ?> output, CallbackInfo ci) {
        LegacyState.endShader();
    }

    @Redirect(method = LOAD_SHADER_DESC,
            at = @At(value = "INVOKE",
                    target = "Lnet/minecraft/server/packs/resources/Resource;openAsReader()Ljava/io/BufferedReader;"))
    private static BufferedReader getbackres$replaceReader(Resource resource) throws IOException {
        return LegacyState.openShader(resource);
    }
}

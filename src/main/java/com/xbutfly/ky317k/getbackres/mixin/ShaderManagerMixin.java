package com.xbutfly.ky317k.getbackres.mixin;

import com.google.common.collect.ImmutableMap;
import com.mojang.renderpearl.api.pipeline.ShaderType;
import com.xbutfly.ky317k.getbackres.runtime.LegacyState;
import java.io.IOException;
import java.io.StringWriter;
import net.minecraft.client.renderer.ShaderManager;
import net.minecraft.resources.Identifier;
import net.minecraft.server.packs.resources.Resource;
import net.minecraft.server.packs.resources.ResourceManager;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.Redirect;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** 26.3 loads raw sources synchronously before asynchronous compilation. */
@Mixin(ShaderManager.class)
public class ShaderManagerMixin {
    @Inject(method="loadConfigs",at=@At("HEAD"))
    private static void getbackres$begin(ResourceManager manager,CallbackInfoReturnable<?> cir) {
        LegacyState.beginReload(manager);
    }
    @Inject(method="loadConfigs",at=@At("RETURN"))
    private static void getbackres$end(ResourceManager manager,CallbackInfoReturnable<?> cir) {
        LegacyState.endReload();
    }
    @Inject(method="loadShader",at=@At("HEAD"))
    private static void getbackres$shader(Identifier id,Resource resource,ShaderType type,
                                         ImmutableMap.Builder<?,?> output,CallbackInfo ci) {
        LegacyState.noteShader(id);
    }
    @Inject(method="loadShader",at=@At("RETURN"))
    private static void getbackres$done(Identifier id,Resource resource,ShaderType type,
                                       ImmutableMap.Builder<?,?> output,CallbackInfo ci) {
        LegacyState.endShader();
    }
    @Redirect(method="loadShader",at=@At(value="INVOKE",
            target="Lnet/minecraft/server/packs/resources/Resource;readAllAsString()Ljava/lang/String;"))
    private static String getbackres$source(Resource resource) throws IOException {
        try(var reader=LegacyState.openShader(resource)) {
            var writer=new StringWriter();reader.transferTo(writer);return writer.toString();
        }
    }
}

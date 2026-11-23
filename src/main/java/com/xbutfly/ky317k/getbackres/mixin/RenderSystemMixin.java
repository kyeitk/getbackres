package com.xbutfly.ky317k.getbackres.mixin;

import com.mojang.blaze3d.pipeline.PipelineCache;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.renderpearl.api.pipeline.ShaderType;
import com.xbutfly.ky317k.getbackres.runtime.LegacyState;
import net.minecraft.resources.Identifier;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(RenderSystem.class)
public class RenderSystemMixin {
    @Inject(method="setCurrentPipelineCache",at=@At("RETURN"))
    private static void getbackres$applied(PipelineCache cache,CallbackInfoReturnable<PipelineCache> cir) {
        String source=cache==null?null:((PipelineCacheAccessor)cache).getbackres$source().getShader(
                Identifier.fromNamespaceAndPath("minecraft","core/position_tex_color"),ShaderType.VERTEX);
        LegacyState.appliedSource(source);
    }
}

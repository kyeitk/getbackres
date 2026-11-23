package com.xbutfly.ky317k.getbackres.mixin;

import com.mojang.blaze3d.PrimitiveTopology;
import com.mojang.blaze3d.buffers.GpuBufferSlice;
import com.mojang.blaze3d.pipeline.RenderPipeline;
import com.mojang.blaze3d.shaders.ShaderType;
import com.mojang.blaze3d.systems.RenderPass;
import com.xbutfly.ky317k.getbackres.render.QuadPhase;
import com.xbutfly.ky317k.getbackres.Getbackres;
import com.xbutfly.ky317k.getbackres.config.GbrConfig;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.render.GuiRenderer;
import net.minecraft.resources.Identifier;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Redirect;

/** The shared GUI buffer is stride-aligned, but its base vertex need not be quad-aligned. */
@Mixin(GuiRenderer.class)
public class GuiRendererMixin {
    @Unique private static final Identifier getbackres$TARGET =
            Identifier.fromNamespaceAndPath("minecraft", "core/position_tex_color");
    @Unique private RenderPipeline getbackres$pipeline;
    @Unique private GpuBufferSlice getbackres$vertices;
    @Unique private int getbackres$reportedPhases;

    @Redirect(method = "executeDraw", at = @At(value = "INVOKE",
            target = "Lcom/mojang/blaze3d/systems/RenderPass;setPipeline(Lcom/mojang/blaze3d/pipeline/RenderPipeline;)V"))
    private void getbackres$pipeline(RenderPass pass, RenderPipeline pipeline) {
        getbackres$pipeline = pipeline;
        getbackres$vertices = null;
        pass.setPipeline(pipeline);
    }

    @Redirect(method = "executeDraw", at = @At(value = "INVOKE",
            target = "Lcom/mojang/blaze3d/systems/RenderPass;setVertexBuffer(ILcom/mojang/blaze3d/buffers/GpuBufferSlice;)V"))
    private void getbackres$vertices(RenderPass pass, int slot, GpuBufferSlice vertices) {
        if (slot == 0) getbackres$vertices = vertices;
        pass.setVertexBuffer(slot, vertices);
    }

    @Redirect(method = "executeDraw", at = @At(value = "INVOKE",
            target = "Lcom/mojang/blaze3d/systems/RenderPass;drawIndexed(IIIII)V"))
    private void getbackres$localQuadIds(RenderPass pass, int count, int instances,
                                       int firstIndex, int baseVertex, int firstInstance) {
        RenderPipeline pipeline = getbackres$pipeline;
        GpuBufferSlice vertices = getbackres$vertices;
        if (pipeline != null && vertices != null && baseVertex >= 0 && (baseVertex & 3) != 0
                && pipeline.getPrimitiveTopology() == PrimitiveTopology.QUADS
                && getbackres$TARGET.equals(pipeline.getVertexShader())) {
            // Query the applied shader, not a pending reload. Other packs/dry_run remain untouched.
            String shader = Minecraft.getInstance().getShaderManager().getShader(getbackres$TARGET, ShaderType.VERTEX);
            if (shader != null && shader.contains("#define GBR_DRAW_LOCAL_QUADS 1")) {
                int phase = baseVertex & 3;
                int stride = pipeline.getVertexFormatBinding(0).getVertexSize();
                long shift = QuadPhase.byteShift(baseVertex, stride, vertices.length());
                pass.setVertexBuffer(0, vertices.slice(shift, vertices.length() - shift));
                baseVertex -= phase;
                if (GbrConfig.verbose() && (getbackres$reportedPhases & (1 << phase)) == 0) {
                    getbackres$reportedPhases |= 1 << phase;
                    Getbackres.LOG.info("[getbackres] GUI 批处理相位修正 phase={} stride={}，顶点字节地址保持不变", phase, stride);
                }
            }
        }
        pass.drawIndexed(count, instances, firstIndex, baseVertex, firstInstance);
    }
}

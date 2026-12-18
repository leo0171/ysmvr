package com.elfmcys.ysmvr.mixin;

import com.elfmcys.ysmvr.StandingVerification;
import com.elfmcys.yesstevemodel.client.entity.LivingAnimatable;
import com.elfmcys.yesstevemodel.client.renderer.ModelPreviewRenderer;
import com.elfmcys.yesstevemodel.geckolib3.geo.GeoReplacedEntityRenderer;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import net.minecraft.client.renderer.MultiBufferSource;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(value = GeoReplacedEntityRenderer.class, remap = false)
public abstract class MixinGeoReplacedEntityRenderer {
    @Inject(method = "renderEarly(Lcom/elfmcys/yesstevemodel/client/entity/LivingAnimatable;Lcom/mojang/blaze3d/vertex/PoseStack;FLnet/minecraft/client/renderer/MultiBufferSource;Lcom/mojang/blaze3d/vertex/VertexConsumer;IIFFFF)V",
            at = @At("RETURN"), remap = false)
    private void ysmvr$sampleMesh(LivingAnimatable<?> animated, PoseStack stack, float partialTick,
                                  MultiBufferSource buffers, VertexConsumer vertices, int light, int overlay,
                                  float red, float green, float blue, float alpha, CallbackInfo ci) {
        if (!ModelPreviewRenderer.isPreview() && !ModelPreviewRenderer.isExtraPlayer()) {
            StandingVerification.sampleDraw(animated.getEntity(), stack, partialTick);
        }
    }
}

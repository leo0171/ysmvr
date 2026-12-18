package com.elfmcys.ysmvr.mixin;

import com.elfmcys.ysmvr.DetachedHands;
import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.ItemInHandRenderer;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.world.entity.HumanoidArm;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

// Hide the vanilla arm after the world renderer has supplied both YSM fists.
@Mixin(value = ItemInHandRenderer.class, priority = 1100)
public abstract class MixinControllerHands {
    @Inject(method = {"renderPlayerArm", "m_109346_"}, at = @At("HEAD"), cancellable = true, remap = false)
    private void ysmvr$omitOrdinaryArm(PoseStack stack, MultiBufferSource buffers, int light, float equip,
                                       float swing, HumanoidArm arm, CallbackInfo ci) {
        if (DetachedHands.active(Minecraft.getInstance().player)) ci.cancel();
    }
}

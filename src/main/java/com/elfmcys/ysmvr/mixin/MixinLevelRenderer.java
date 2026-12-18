package com.elfmcys.ysmvr.mixin;

import com.elfmcys.ysmvr.StandingVerification;
import com.elfmcys.ysmvr.DetachedHands;
import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.client.renderer.LevelRenderer;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.world.entity.Entity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(LevelRenderer.class)
public abstract class MixinLevelRenderer {
    @Inject(method = {"renderLevel", "m_109599_"}, at = @At("HEAD"), remap = false)
    private void ysmvr$beginWorldPass(CallbackInfo ci) {
        DetachedHands.beginWorldPass();
    }

    // LevelRenderer.renderEntity in named development and Forge 1.20.1 production mappings.
    @Inject(method = {"renderEntity", "m_109517_"}, at = @At("HEAD"), remap = false)
    private void ysmvr$beginWorldEntity(Entity entity, double x, double y, double z, float partialTick,
                                        PoseStack stack, MultiBufferSource buffers, CallbackInfo ci) {
        StandingVerification.beginWorldEntity(entity, x, y, z, stack);
        if (entity instanceof LocalPlayer player) {
            DetachedHands.drawWorld(player, stack, new net.minecraft.world.phys.Vec3(x, y, z), buffers, false);
        }
    }

    @Inject(method = {"renderEntity", "m_109517_"}, at = @At("RETURN"), remap = false)
    private void ysmvr$endWorldEntity(Entity entity, double x, double y, double z, float partialTick,
                                      PoseStack stack, MultiBufferSource buffers, CallbackInfo ci) {
        StandingVerification.endWorldEntity(entity);
    }
}

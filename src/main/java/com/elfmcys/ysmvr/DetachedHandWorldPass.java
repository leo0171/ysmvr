package com.elfmcys.ysmvr;

import net.minecraft.client.Minecraft;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.RenderLevelStageEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

/** Covers first-person configurations in which Minecraft skips the local player's entity draw. */
@Mod.EventBusSubscriber(modid = YsmVrMod.MOD_ID, value = Dist.CLIENT, bus = Mod.EventBusSubscriber.Bus.FORGE)
public final class DetachedHandWorldPass {
    @SubscribeEvent
    public static void afterEntities(RenderLevelStageEvent event) {
        if (event.getStage() != RenderLevelStageEvent.Stage.AFTER_ENTITIES) return;
        var mc = Minecraft.getInstance();
        DetachedHands.drawWorld(mc.player, event.getPoseStack(), event.getCamera().getPosition(),
                mc.renderBuffers().bufferSource(), true);
    }
}

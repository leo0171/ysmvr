package com.elfmcys.ysmvr;

import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.api.distmarker.OnlyIn;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

/** 延迟坐标验证的客户端 tick 驱动。 */
@OnlyIn(Dist.CLIENT)
@Mod.EventBusSubscriber(modid = YsmVrMod.MOD_ID, bus = Mod.EventBusSubscriber.Bus.FORGE)
public final class YsmVrVerifyTicker {

    private YsmVrVerifyTicker() {
    }

    @SubscribeEvent
    public static void onClientTick(TickEvent.ClientTickEvent event) {
        if (event.phase == TickEvent.Phase.END) {
            YsmVrCommands.tickVerify();
        }
    }
}
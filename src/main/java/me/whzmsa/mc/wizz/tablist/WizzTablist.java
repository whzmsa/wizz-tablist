package me.whzmsa.mc.wizz.tablist;

import net.fabricmc.api.ModInitializer;
import net.fabricmc.loader.api.FabricLoader;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.fabricmc.fabric.api.networking.v1.ServerPlayConnectionEvents;

public final class WizzTablist implements ModInitializer {
    @Override public void onInitialize() {
        TabListManager.init(FabricLoader.getInstance().getConfigDir());
        ServerTickEvents.END_SERVER_TICK.register(TabListManager::onTick);
        ServerPlayConnectionEvents.JOIN.register((handler, sender, server) -> TabListManager.onJoin(server, handler.getPlayer()));
    }
}

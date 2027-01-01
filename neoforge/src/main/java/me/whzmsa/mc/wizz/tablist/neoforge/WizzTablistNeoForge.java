package me.whzmsa.mc.wizz.tablist.neoforge;

import me.whzmsa.mc.wizz.tablist.TabListManager;
import net.minecraft.server.level.ServerPlayer;
import net.neoforged.fml.common.Mod;
import net.neoforged.fml.loading.FMLPaths;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import net.neoforged.neoforge.event.tick.ServerTickEvent;

@Mod("wizz_tablist")
public final class WizzTablistNeoForge {
    public WizzTablistNeoForge() {
        TabListManager.init(FMLPaths.CONFIGDIR.get());
        NeoForge.EVENT_BUS.addListener((ServerTickEvent.Post e) -> TabListManager.onTick(e.getServer()));
        NeoForge.EVENT_BUS.addListener((PlayerEvent.PlayerLoggedInEvent e) -> {
            if (e.getEntity() instanceof ServerPlayer player) TabListManager.onJoin(player.level().getServer(), player);
        });
    }
}

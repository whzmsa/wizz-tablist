package me.whzmsa.mc.wizz.tablist;
import net.fabricmc.api.ModInitializer;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
public final class WizzTablist implements ModInitializer {
    public static final Logger LOGGER = LoggerFactory.getLogger("wizz_tablist");
    @Override public void onInitialize() { TabListManager.init(); }
}

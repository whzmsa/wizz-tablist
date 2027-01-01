package me.whzmsa.mc.wizz.tablist;

import java.util.ArrayList;
import java.util.List;

/** Contents of {@code config/tab.json}. */
public final class TabConfig {
	public boolean enabled = true;
	public int updateIntervalTicks = 20;
	public Title title = new Title();
	public List<String> header = new ArrayList<>(List.of(
		"&8▬▬▬▬▬▬▬▬▬▬▬▬"
	));
	public List<String> footer = new ArrayList<>(List.of(
		"&7Online &f{online}&8/&7{max}",
		"&7TPS &a{tps} &8│ &7Time &f{time}"
	));

	public static final class Title {
		public String text = "Server";
		public boolean gradient = true;
		public String gradientFrom = "#5BD1FF";
		public String gradientTo = "#B45CFF";
	}
}

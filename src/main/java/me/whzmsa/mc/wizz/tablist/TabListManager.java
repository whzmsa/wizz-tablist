package me.whzmsa.mc.wizz.tablist;

import java.nio.file.Files;
import java.nio.file.Path;
import java.time.LocalTime;
import java.time.format.DateTimeFormatter;
import java.util.Locale;
import java.util.ArrayList;
import java.util.List;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.JsonParseException;

import me.whzmsa.mc.wizz.core.LegacyText;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.fabricmc.fabric.api.networking.v1.ServerPlayConnectionEvents;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.network.protocol.game.ClientboundTabListPacket;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.players.PlayerList;

/**
 * Draws a custom tab list (header + footer) driven by {@code config/tab.json}.
 *
 * <p>Everything is sent with the vanilla {@link ClientboundTabListPacket}, so
 * players do not need this mod installed on their client to see it.
 */
public final class TabListManager {
	private static final Gson GSON = new GsonBuilder().setPrettyPrinting().disableHtmlEscaping().create();
	private static final Path CONFIG_PATH = FabricLoader.getInstance().getConfigDir().resolve("tab.json");
	private static final DateTimeFormatter CLOCK = DateTimeFormatter.ofPattern("HH:mm");

	private static TabConfig config = new TabConfig();
	private static long loadedMtime = Long.MIN_VALUE;
	private static int tickCounter;
	private static boolean wasEnabled;
	private static Component cachedTitle;
	private static List<Line> headerLines = List.of();
	private static List<Line> footerLines = List.of();

	private TabListManager() {
	}

	public static void init() {
		cacheConfigText();
		loadConfig(true);

		ServerTickEvents.END_SERVER_TICK.register(server -> {
			tickCounter++;

			// Check for config edits once per second; applies without a server restart.
			if (tickCounter % 20 == 0) {
				loadConfig(false);
			}

			int interval = Math.max(1, config.updateIntervalTicks);
			if (tickCounter % interval == 0) {
				refresh(server);
			}
		});

		// Send the tab list right away instead of making players wait for the next update.
		ServerPlayConnectionEvents.JOIN.register((handler, sender, server) -> {
			if (config.enabled) {
				sendTo(server, handler.getPlayer());
			}
		});
	}

	private static void refresh(MinecraftServer server) {
		PlayerList playerList = server.getPlayerList();
		if (playerList.getPlayerCount() == 0) {
			wasEnabled = config.enabled;
			return;
		}

		if (!config.enabled) {
			if (wasEnabled) {
				ClientboundTabListPacket cleared = new ClientboundTabListPacket(Component.empty(), Component.empty());
				for (ServerPlayer player : playerList.getPlayers()) {
					player.connection.send(cleared);
				}
			}

			wasEnabled = false;
			return;
		}

		wasEnabled = true;

		SharedValues shared = new SharedValues(server);
		for (ServerPlayer player : playerList.getPlayers()) {
			sendTo(shared, player);
		}
	}

	private static void sendTo(MinecraftServer server, ServerPlayer player) {
		sendTo(new SharedValues(server), player);
	}

	private static void sendTo(SharedValues shared, ServerPlayer player) {
		Values values = new Values(shared, player);
		player.connection.send(new ClientboundTabListPacket(render(headerLines, cachedTitle, values), render(footerLines, null, values)));
	}

	private static Component render(List<Line> lines, Component title, Values values) {
		MutableComponent result = Component.empty();
		boolean first = true;
		if (title != null) {
			result.append(title);
			first = false;
		}
		for (Line line : lines) {
			if (!first) result.append("\n");
			result.append(line.staticText != null ? line.staticText : LegacyText.parse(values.replace(line.source)));
			first = false;
		}
		return result;
	}

	private static void cacheConfigText() {
		TabConfig.Title title = config.title;
		cachedTitle = title != null && title.text != null && !title.text.isEmpty() ? titleComponent(title) : null;
		headerLines = cacheLines(config.header);
		footerLines = cacheLines(config.footer);
	}

	private static List<Line> cacheLines(List<String> lines) {
		if (lines == null) return List.of();
		List<Line> result = new ArrayList<>(lines.size());
		for (String line : lines) {
			if (line != null) result.add(new Line(line, line.indexOf('{') < 0 ? LegacyText.parse(line) : null));
		}
		return result;
	}

	private record Line(String source, Component staticText) {}

	private static Component titleComponent(TabConfig.Title title) {
		if (!title.gradient) {
			return LegacyText.parse(title.text);
		}

		int from = LegacyText.parseColor(title.gradientFrom, 0x5BD1FF);
		int to = LegacyText.parseColor(title.gradientTo, 0xB45CFF);
		return LegacyText.gradient(title.text, from, to).withStyle(ChatFormatting.BOLD);
	}

	/** Values shared by all players in one refresh, computed only if a line uses them. */
	private static final class SharedValues {
		private final MinecraftServer server;
		private String online, max, tps, mspt, time;
		private SharedValues(MinecraftServer server) { this.server = server; }
		private String get(String key) {
			return switch (key) {
				case "online" -> online != null ? online : (online = String.valueOf(server.getPlayerList().getPlayerCount()));
				case "max" -> max != null ? max : (max = String.valueOf(server.getPlayerList().getMaxPlayers()));
				case "tps" -> tps != null ? tps : (tps = String.format(Locale.ROOT, "%.1f", ticksPerSecond()));
				case "mspt" -> mspt != null ? mspt : (mspt = String.format(Locale.ROOT, "%.1f", server.getAverageTickTimeNanos() / 1_000_000.0D));
				case "time" -> time != null ? time : (time = LocalTime.now().format(CLOCK));
				default -> throw new IllegalArgumentException(key);
			};
		}
		private double ticksPerSecond() {
			double value = server.getAverageTickTimeNanos() / 1_000_000.0D;
			return value <= 0.0D ? 20.0D : Math.min(20.0D, 1000.0D / value);
		}
	}

	private static final class Values {
		private static final String[] KEYS = {"online", "max", "tps", "mspt", "ping", "time", "player", "world", "x", "y", "z"};
		private static final String[] TOKENS = {"{online}", "{max}", "{tps}", "{mspt}", "{ping}", "{time}", "{player}", "{world}", "{x}", "{y}", "{z}"};
		private final SharedValues shared;
		private final ServerPlayer player;
		private BlockPos position;
		private Values(SharedValues shared, ServerPlayer player) { this.shared = shared; this.player = player; }
		private String replace(String line) {
			String result = line;
			for (int i = 0; i < KEYS.length; i++) {
				String token = TOKENS[i];
				if (result.contains(token)) result = result.replace(token, value(KEYS[i]));
			}
			return result;
		}
		private BlockPos position() {
			if (position == null) position = player.blockPosition();
			return position;
		}
		private String value(String key) {
			return switch (key) {
				case "online", "max", "tps", "mspt", "time" -> shared.get(key);
				case "ping" -> String.valueOf(player.connection.latency());
				case "player" -> player.getGameProfile().name();
				case "world" -> player.level().dimension().identifier().getPath();
				case "x" -> String.valueOf(position().getX());
				case "y" -> String.valueOf(position().getY());
				case "z" -> String.valueOf(position().getZ());
				default -> throw new IllegalArgumentException(key);
			};
		}
	}

	private static void loadConfig(boolean createIfMissing) {
		try {
			if (!Files.exists(CONFIG_PATH)) {
				if (!createIfMissing) {
					return;
				}

				Files.createDirectories(CONFIG_PATH.getParent());
				TabConfig defaults = new TabConfig();
				Files.writeString(CONFIG_PATH, GSON.toJson(defaults));
				config = defaults;
				cacheConfigText();
				loadedMtime = Files.getLastModifiedTime(CONFIG_PATH).toMillis();
				WizzTablist.LOGGER.info("Created default tab list config at {}", CONFIG_PATH);
				return;
			}

			long mtime = Files.getLastModifiedTime(CONFIG_PATH).toMillis();
			if (mtime == loadedMtime) {
				return;
			}

			TabConfig loaded = GSON.fromJson(Files.readString(CONFIG_PATH), TabConfig.class);
			if (loaded == null) {
				throw new JsonParseException("config is empty");
			}

			config = loaded;
			cacheConfigText();
			loadedMtime = mtime;
			WizzTablist.LOGGER.info("Loaded tab list config from {}", CONFIG_PATH);
		} catch (Exception e) {
			WizzTablist.LOGGER.warn("Could not load tab list config from {}: {}", CONFIG_PATH, e.getMessage());

			// Remember the broken file's timestamp so we don't spam the log every second.
			try {
				loadedMtime = Files.exists(CONFIG_PATH) ? Files.getLastModifiedTime(CONFIG_PATH).toMillis() : loadedMtime;
			} catch (Exception ignored) {
			}
		}
	}
}

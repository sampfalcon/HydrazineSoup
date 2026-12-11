package minecartnoairdrag;

import com.mojang.brigadier.CommandDispatcher;
import com.mojang.brigadier.arguments.FloatArgumentType;
import com.mojang.brigadier.context.CommandContext;
import net.fabricmc.api.ModInitializer;
import net.fabricmc.fabric.api.command.v2.CommandRegistrationCallback;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.network.chat.Component;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.io.IOException;
import java.io.Reader;
import java.io.Writer;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardOpenOption;
import java.util.Properties;

/**
 * Entrypoint, config storage, and commands for Minecart No Air Drag.
 */
public class MinecartNoAirDragMod implements ModInitializer {
	public static final String MOD_ID = "minecart_no_air_drag";
	public static final float DEFAULT_AIR_DRAG = 1.0F;
	public static final float VANILLA_AIR_DRAG = 0.95F;
	public static final float MIN_AIR_DRAG = 0.0F;
	public static final float MAX_AIR_DRAG = 1.5F;

	private static final Logger LOGGER = LoggerFactory.getLogger(MOD_ID);
	private static final Path CONFIG_PATH = FabricLoader.getInstance()
			.getConfigDir()
			.resolve("minecart_no_air_drag.properties");
	private static final String AIR_DRAG_KEY = "air_drag";

	private static volatile float airDrag = DEFAULT_AIR_DRAG;

	@Override
	public void onInitialize() {
		reloadConfig();
		LOGGER.info("Minecart No Air Drag initialized: air_drag = {} (vanilla = {}).", airDrag, VANILLA_AIR_DRAG);
		CommandRegistrationCallback.EVENT.register((dispatcher, registryAccess, environment) ->
				registerCommands(dispatcher));
	}

	public static float getAirDrag() {
		return airDrag;
	}

	public static synchronized void setAirDrag(float value) {
		if (!Float.isFinite(value) || value < MIN_AIR_DRAG || value > MAX_AIR_DRAG) {
			throw new IllegalArgumentException(
					"air_drag must be between " + MIN_AIR_DRAG + " and " + MAX_AIR_DRAG + ", got " + value);
		}
		airDrag = value;
		saveConfig();
	}

	public static synchronized void reloadConfig() {
		airDrag = loadConfig();
	}

	private static void registerCommands(CommandDispatcher<CommandSourceStack> dispatcher) {
		var root = Commands.literal("minecartairdrag")
				.requires(Commands.hasPermission(Commands.LEVEL_GAMEMASTERS))
				.executes(MinecartNoAirDragMod::executeGet)
				.then(Commands.literal("get")
						.executes(MinecartNoAirDragMod::executeGet))
				.then(Commands.literal("set")
						.then(Commands.argument("value", FloatArgumentType.floatArg(MIN_AIR_DRAG, MAX_AIR_DRAG))
								.executes(MinecartNoAirDragMod::executeSet)))
				.then(Commands.literal("reset")
						.executes(MinecartNoAirDragMod::executeReset))
				.then(Commands.literal("vanilla")
						.executes(MinecartNoAirDragMod::executeVanilla))
				.then(Commands.literal("reload")
						.executes(MinecartNoAirDragMod::executeReload));

		var registered = dispatcher.register(root);
		dispatcher.register(Commands.literal("minecartdrag")
				.requires(Commands.hasPermission(Commands.LEVEL_GAMEMASTERS))
				.executes(MinecartNoAirDragMod::executeGet)
				.redirect(registered));
	}

	private static int executeGet(CommandContext<CommandSourceStack> context) {
		float current = getAirDrag();
		context.getSource().sendSuccess(
				() -> Component.literal(
						"Minecart air drag is " + current + " (1.0 = no air drag, 0.95 = vanilla)"),
				false);
		return 1;
	}

	private static int executeSet(CommandContext<CommandSourceStack> context) {
		float value = FloatArgumentType.getFloat(context, "value");
		setAirDrag(value);
		context.getSource().sendSuccess(
				() -> Component.literal("Set minecart air drag to " + value),
				true);
		return 1;
	}

	private static int executeReset(CommandContext<CommandSourceStack> context) {
		setAirDrag(DEFAULT_AIR_DRAG);
		context.getSource().sendSuccess(
				() -> Component.literal("Reset minecart air drag to " + DEFAULT_AIR_DRAG + " (no air drag)"),
				true);
		return 1;
	}

	private static int executeVanilla(CommandContext<CommandSourceStack> context) {
		setAirDrag(VANILLA_AIR_DRAG);
		context.getSource().sendSuccess(
				() -> Component.literal("Set minecart air drag to " + VANILLA_AIR_DRAG + " (vanilla)"),
				true);
		return 1;
	}

	private static int executeReload(CommandContext<CommandSourceStack> context) {
		reloadConfig();
		float current = getAirDrag();
		context.getSource().sendSuccess(
				() -> Component.literal("Reloaded minecart air drag config: " + current),
				true);
		return 1;
	}

	private static float loadConfig() {
		if (!Files.exists(CONFIG_PATH)) {
			writeConfig(DEFAULT_AIR_DRAG);
			return DEFAULT_AIR_DRAG;
		}
		Properties properties = new Properties();
		try (Reader reader = Files.newBufferedReader(CONFIG_PATH, StandardCharsets.UTF_8)) {
			properties.load(reader);
			String raw = properties.getProperty(AIR_DRAG_KEY);
			if (raw == null || raw.isBlank()) {
				writeConfig(DEFAULT_AIR_DRAG);
				return DEFAULT_AIR_DRAG;
			}
			float parsed = Float.parseFloat(raw.trim());
			if (!Float.isFinite(parsed) || parsed < MIN_AIR_DRAG || parsed > MAX_AIR_DRAG) {
				LOGGER.warn("Invalid {} '{}' in {}; using default {}", AIR_DRAG_KEY, raw, CONFIG_PATH, DEFAULT_AIR_DRAG);
				return DEFAULT_AIR_DRAG;
			}
			return parsed;
		} catch (IOException | NumberFormatException e) {
			LOGGER.warn("Failed to read {}; using default {}", CONFIG_PATH, DEFAULT_AIR_DRAG, e);
			return DEFAULT_AIR_DRAG;
		}
	}

	private static void saveConfig() {
		writeConfig(airDrag);
	}

	private static void writeConfig(float value) {
		Properties properties = new Properties();
		properties.setProperty(AIR_DRAG_KEY, Float.toString(value));
		try {
			Files.createDirectories(CONFIG_PATH.getParent());
			try (Writer writer = Files.newBufferedWriter(
					CONFIG_PATH,
					StandardCharsets.UTF_8,
					StandardOpenOption.CREATE,
					StandardOpenOption.TRUNCATE_EXISTING,
					StandardOpenOption.WRITE)) {
				properties.store(writer, "Minecart No Air Drag configuration (1.0 = no air drag, 0.95 = vanilla)");
			}
		} catch (IOException e) {
			LOGGER.warn("Failed to write {}", CONFIG_PATH, e);
		}
	}
}

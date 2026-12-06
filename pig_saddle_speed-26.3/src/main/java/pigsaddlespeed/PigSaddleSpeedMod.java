package pigsaddlespeed;

import com.mojang.brigadier.CommandDispatcher;
import com.mojang.brigadier.arguments.DoubleArgumentType;
import com.mojang.brigadier.arguments.IntegerArgumentType;
import com.mojang.brigadier.arguments.StringArgumentType;
import com.mojang.brigadier.context.CommandContext;
import com.mojang.brigadier.suggestion.Suggestions;
import com.mojang.brigadier.suggestion.SuggestionsBuilder;
import net.fabricmc.api.ModInitializer;
import net.fabricmc.fabric.api.command.v2.CommandRegistrationCallback;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.commands.SharedSuggestionProvider;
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
import java.util.ArrayList;
import java.util.EnumMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Properties;
import java.util.concurrent.CompletableFuture;

public final class PigSaddleSpeedMod implements ModInitializer {
	public static final String MOD_ID = "pig_saddle_speed";
	public static final double MIN_MULTIPLIER = 1.0;
	public static final double MAX_MULTIPLIER = 10.0;
	public static final int MIN_CARROT_DURABILITY = 1;
	public static final int MAX_CARROT_DURABILITY = 10000;

	private static final Logger LOGGER = LoggerFactory.getLogger(MOD_ID);
	private static final Path CONFIG_PATH = FabricLoader.getInstance()
			.getConfigDir()
			.resolve("pig_saddle_speed.properties");
	private static final String LEGACY_MULTIPLIER_KEY = "movement_speed_multiplier";
	private static final String CARROT_DURABILITY_KEY = "carrot_on_a_stick_durability";
	private static final double DEFAULT_MULTIPLIER = 1.5;
	private static final int DEFAULT_CARROT_DURABILITY = 250;

	private static volatile Map<MountType, Double> movementSpeedMultipliers = Map.of();
	private static volatile int carrotOnAStickDurability = DEFAULT_CARROT_DURABILITY;

	@Override
	public void onInitialize() {
		reloadConfig();
		for (MountType mountType : MountType.values()) {
			LOGGER.info("{} movement speed multiplier: {}x",
					mountType.getConfigName(),
					getMovementSpeedMultiplier(mountType));
		}
		LOGGER.info("Carrot on a Stick durability: {}", getCarrotOnAStickDurability());
		CommandRegistrationCallback.EVENT.register((dispatcher, registryAccess, environment) ->
				registerCommands(dispatcher));
	}

	public static double getMovementSpeedMultiplier(MountType mountType) {
		Double multiplier = movementSpeedMultipliers.get(mountType);
		if (multiplier == null) {
			throw new IllegalStateException("Movement speed multiplier has not been loaded for " + mountType);
		}
		return multiplier;
	}

	public static int getCarrotOnAStickDurability() {
		return carrotOnAStickDurability;
	}

	public static synchronized void setMovementSpeedMultiplier(MountType mountType, double multiplier) {
		validateMultiplier(mountType.getConfigKey(), multiplier);
		EnumMap<MountType, Double> updated = new EnumMap<>(MountType.class);
		updated.putAll(movementSpeedMultipliers);
		updated.put(mountType, multiplier);
		movementSpeedMultipliers = Map.copyOf(updated);
		saveConfig();
	}

	public static synchronized void setAllMovementSpeedMultipliers(double multiplier) {
		validateMultiplier("all", multiplier);
		EnumMap<MountType, Double> updated = new EnumMap<>(MountType.class);
		for (MountType mountType : MountType.values()) {
			updated.put(mountType, multiplier);
		}
		movementSpeedMultipliers = Map.copyOf(updated);
		saveConfig();
	}

	public static synchronized void setCarrotOnAStickDurability(int durability) {
		validateCarrotDurability(durability);
		carrotOnAStickDurability = durability;
		saveConfig();
	}

	public static synchronized void reloadConfig() {
		LoadedConfig loaded = loadConfig();
		movementSpeedMultipliers = Map.copyOf(loaded.multipliers);
		carrotOnAStickDurability = loaded.carrotDurability;
	}

	private static void registerCommands(CommandDispatcher<CommandSourceStack> dispatcher) {
		var root = Commands.literal("pigsaddlespeed")
				.requires(Commands.hasPermission(Commands.LEVEL_GAMEMASTERS))
				.then(Commands.literal("get")
						.executes(PigSaddleSpeedMod::executeGetAll)
						.then(Commands.argument("mount", StringArgumentType.word())
								.suggests(PigSaddleSpeedMod::suggestMountNames)
								.executes(PigSaddleSpeedMod::executeGetSingle)))
				.then(Commands.literal("set")
						.then(Commands.argument("mount", StringArgumentType.word())
								.suggests(PigSaddleSpeedMod::suggestMountNamesWithAll)
								.then(Commands.argument("multiplier", DoubleArgumentType.doubleArg(MIN_MULTIPLIER, MAX_MULTIPLIER))
										.executes(PigSaddleSpeedMod::executeSet))))
				.then(Commands.literal("carrot_durability")
						.then(Commands.literal("get")
								.executes(PigSaddleSpeedMod::executeGetCarrotDurability))
						.then(Commands.literal("set")
								.then(Commands.argument("durability", IntegerArgumentType.integer(MIN_CARROT_DURABILITY, MAX_CARROT_DURABILITY))
										.executes(PigSaddleSpeedMod::executeSetCarrotDurability))))
				.then(Commands.literal("reload")
						.executes(PigSaddleSpeedMod::executeReload));

		var registered = dispatcher.register(root);
		dispatcher.register(Commands.literal("mountspeed")
				.requires(Commands.hasPermission(Commands.LEVEL_GAMEMASTERS))
				.redirect(registered));
	}

	private static CompletableFuture<Suggestions> suggestMountNames(
			CommandContext<CommandSourceStack> context,
			SuggestionsBuilder builder
	) {
		List<String> names = new ArrayList<>();
		for (MountType mountType : MountType.values()) {
			names.add(mountType.getConfigName());
		}
		return SharedSuggestionProvider.suggest(names, builder);
	}

	private static CompletableFuture<Suggestions> suggestMountNamesWithAll(
			CommandContext<CommandSourceStack> context,
			SuggestionsBuilder builder
	) {
		List<String> names = new ArrayList<>();
		names.add("all");
		for (MountType mountType : MountType.values()) {
			names.add(mountType.getConfigName());
		}
		return SharedSuggestionProvider.suggest(names, builder);
	}

	private static int executeGetAll(CommandContext<CommandSourceStack> context) {
		StringBuilder summary = new StringBuilder("Mount speed multipliers:");
		for (MountType mountType : MountType.values()) {
			summary.append("\n- ")
					.append(mountType.getConfigName())
					.append(": ")
					.append(getMovementSpeedMultiplier(mountType))
					.append("x");
		}
		summary.append("\n- carrot_on_a_stick_durability: ")
				.append(getCarrotOnAStickDurability());
		String text = summary.toString();
		context.getSource().sendSuccess(() -> Component.literal(text), false);
		return 1;
	}

	private static int executeGetSingle(CommandContext<CommandSourceStack> context) {
		String mountName = StringArgumentType.getString(context, "mount");
		MountType mountType = MountType.fromConfigName(mountName);
		if (mountType == null) {
			context.getSource().sendFailure(Component.literal("Unknown mount type: " + mountName));
			return 0;
		}
		double value = getMovementSpeedMultiplier(mountType);
		context.getSource().sendSuccess(
				() -> Component.literal(mountType.getConfigName() + " speed multiplier is " + value + "x"),
				false
		);
		return 1;
	}

	private static int executeSet(CommandContext<CommandSourceStack> context) {
		String target = StringArgumentType.getString(context, "mount");
		double multiplier = DoubleArgumentType.getDouble(context, "multiplier");

		if ("all".equalsIgnoreCase(target)) {
			setAllMovementSpeedMultipliers(multiplier);
			context.getSource().sendSuccess(
					() -> Component.literal("Set all mount speed multipliers to " + multiplier + "x"),
					true
			);
			return 1;
		}

		MountType mountType = MountType.fromConfigName(target);
		if (mountType == null) {
			context.getSource().sendFailure(Component.literal("Unknown mount type: " + target));
			return 0;
		}

		setMovementSpeedMultiplier(mountType, multiplier);
		context.getSource().sendSuccess(
				() -> Component.literal("Set " + mountType.getConfigName() + " speed multiplier to " + multiplier + "x"),
				true
		);
		return 1;
	}

	private static int executeGetCarrotDurability(CommandContext<CommandSourceStack> context) {
		int durability = getCarrotOnAStickDurability();
		context.getSource().sendSuccess(
				() -> Component.literal("Carrot on a Stick durability is " + durability),
				false
		);
		return 1;
	}

	private static int executeSetCarrotDurability(CommandContext<CommandSourceStack> context) {
		int durability = IntegerArgumentType.getInteger(context, "durability");
		setCarrotOnAStickDurability(durability);
		context.getSource().sendSuccess(
				() -> Component.literal("Set Carrot on a Stick durability to " + durability),
				true
		);
		return 1;
	}

	private static int executeReload(CommandContext<CommandSourceStack> context) {
		reloadConfig();
		context.getSource().sendSuccess(
				() -> Component.literal("Reloaded pig_saddle_speed configuration."),
				true
		);
		return 1;
	}

	private static LoadedConfig loadConfig() {
		try {
			Files.createDirectories(CONFIG_PATH.getParent());
			Properties properties = new Properties();
			boolean configExists = Files.exists(CONFIG_PATH);

			if (configExists) {
				try (Reader reader = Files.newBufferedReader(CONFIG_PATH, StandardCharsets.UTF_8)) {
					properties.load(reader);
				}
			}

			String legacyValue = properties.getProperty(LEGACY_MULTIPLIER_KEY);
			boolean needsMigration = legacyValue != null;
			EnumMap<MountType, Double> multipliers = new EnumMap<>(MountType.class);
			Double legacyMultiplier = null;

			for (MountType mountType : MountType.values()) {
				String configuredValue = properties.getProperty(mountType.getConfigKey());
				if (configuredValue == null) {
					if (legacyValue != null) {
						if (legacyMultiplier == null) {
							legacyMultiplier = parseMultiplier(LEGACY_MULTIPLIER_KEY, legacyValue);
						}
						multipliers.put(mountType, legacyMultiplier);
					} else {
						multipliers.put(mountType, DEFAULT_MULTIPLIER);
					}
					properties.setProperty(
							mountType.getConfigKey(),
							Double.toString(multipliers.get(mountType)));
					needsMigration = true;
				} else {
					multipliers.put(mountType, parseMultiplier(mountType.getConfigKey(), configuredValue));
				}
			}

			int carrotDurability;
			String configuredDurability = properties.getProperty(CARROT_DURABILITY_KEY);
			if (configuredDurability == null) {
				carrotDurability = DEFAULT_CARROT_DURABILITY;
				properties.setProperty(CARROT_DURABILITY_KEY, Integer.toString(carrotDurability));
				needsMigration = true;
			} else {
				carrotDurability = parseCarrotDurability(configuredDurability);
			}

			if (legacyValue != null) {
				properties.remove(LEGACY_MULTIPLIER_KEY);
			}

			if (needsMigration) {
				writeProperties(properties);
			}

			return new LoadedConfig(multipliers, carrotDurability);
		} catch (IOException exception) {
			throw new IllegalStateException("Could not read or create config file " + CONFIG_PATH, exception);
		}
	}

	private static void saveConfig() {
		try {
			Files.createDirectories(CONFIG_PATH.getParent());
			Properties properties = new Properties();
			for (MountType mountType : MountType.values()) {
				properties.setProperty(
						mountType.getConfigKey(),
						Double.toString(getMovementSpeedMultiplier(mountType))
				);
			}
			properties.setProperty(CARROT_DURABILITY_KEY, Integer.toString(carrotOnAStickDurability));
			writeProperties(properties);
		} catch (IOException exception) {
			throw new IllegalStateException("Could not write config file " + CONFIG_PATH, exception);
		}
	}

	private static void writeProperties(Properties properties) throws IOException {
		try (Writer writer = Files.newBufferedWriter(
				CONFIG_PATH,
				StandardCharsets.UTF_8,
				StandardOpenOption.CREATE,
				StandardOpenOption.TRUNCATE_EXISTING,
				StandardOpenOption.WRITE
		)) {
			properties.store(writer, "Per-mount movement speed multipliers (1.0-10.0) and Carrot on a Stick durability.");
		}
	}

	private static double parseMultiplier(String key, String configuredValue) {
		double multiplier;
		try {
			multiplier = Double.parseDouble(configuredValue.trim());
		} catch (NumberFormatException exception) {
			throw new IllegalStateException("Invalid " + key + " in " + CONFIG_PATH, exception);
		}
		validateMultiplier(key, multiplier);
		return multiplier;
	}

	private static void validateMultiplier(String key, double multiplier) {
		if (!Double.isFinite(multiplier) || multiplier < MIN_MULTIPLIER || multiplier > MAX_MULTIPLIER) {
			throw new IllegalStateException(
					key + " must be between " + MIN_MULTIPLIER + " and " + MAX_MULTIPLIER + " in " + CONFIG_PATH
			);
		}
	}

	private static int parseCarrotDurability(String configuredValue) {
		int durability;
		try {
			durability = Integer.parseInt(configuredValue.trim());
		} catch (NumberFormatException exception) {
			throw new IllegalStateException("Invalid " + CARROT_DURABILITY_KEY + " in " + CONFIG_PATH, exception);
		}
		validateCarrotDurability(durability);
		return durability;
	}

	private static void validateCarrotDurability(int durability) {
		if (durability < MIN_CARROT_DURABILITY || durability > MAX_CARROT_DURABILITY) {
			throw new IllegalStateException(
					CARROT_DURABILITY_KEY + " must be between " + MIN_CARROT_DURABILITY + " and " + MAX_CARROT_DURABILITY
			);
		}
	}

	private record LoadedConfig(EnumMap<MountType, Double> multipliers, int carrotDurability) {
	}

	public enum MountType {
		PIG("pig"),
		HORSE("horse"),
		ZOMBIE_HORSE("zombie_horse"),
		SKELETON_HORSE("skeleton_horse"),
		DONKEY("donkey"),
		CAMEL("camel"),
		CAMEL_HUSK("camel_husk"),
		HAPPY_GHAST("happy_ghast"),
		MULE("mule"),
		STRIDER("strider"),
		NAUTILUS("nautilus"),
		ZOMBIE_NAUTILUS("zombie_nautilus"),
		OTHER("other");

		private final String configName;

		MountType(String configName) {
			this.configName = configName;
		}

		public String getConfigName() {
			return configName;
		}

		public String getConfigKey() {
			return configName + "_movement_speed_multiplier";
		}

		public static MountType fromConfigName(String name) {
			String normalized = name.toLowerCase(Locale.ROOT);
			for (MountType mountType : values()) {
				if (mountType.configName.equals(normalized)) {
					return mountType;
				}
			}
			return null;
		}
	}
}

package smartdispensers;

import net.fabricmc.api.ModInitializer;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * Entrypoint for Smart Dispensers.
 */
public class SmartDispensersMod implements ModInitializer {
	public static final String MOD_ID = "smart_dispensers";
	public static final Logger LOGGER = LoggerFactory.getLogger(MOD_ID);

	@Override
	public void onInitialize() {
		LOGGER.info("Smart Dispensers initialized: tool breaking, crop harvesting/replanting, block placing, mob attacking, animal breeding, and Minecart with Dispenser enabled.");
	}
}

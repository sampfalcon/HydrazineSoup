package lookcoords;

import net.fabricmc.api.ModInitializer;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * Entrypoint for Look Coords, enabling 3-token '!' look-target coordinates in commands.
 */
public class LookCoordsMod implements ModInitializer {
	public static final String MOD_ID = "look_coords";
	public static final Logger LOGGER = LoggerFactory.getLogger(MOD_ID);

	@Override
	public void onInitialize() {
		LOGGER.info("Look Coords initialized: 3-token '!' look-target coordinates enabled.");
	}
}

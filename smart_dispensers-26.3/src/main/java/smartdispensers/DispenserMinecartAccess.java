package smartdispensers;

import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.storage.ValueInput;
import net.minecraft.world.level.storage.ValueOutput;

/**
 * Duck interface implemented on MinecartChest via mixin to manage Minecart with Dispenser state.
 */
public interface DispenserMinecartAccess {
	boolean smart_dispensers$isDispenserMinecart();

	void smart_dispensers$initializeDispenserMinecart();

	void smart_dispensers$onTick();

	void smart_dispensers$onActivate(ServerLevel level, BlockPos railPos, boolean powered);

	void smart_dispensers$save(ValueOutput output);

	void smart_dispensers$load(ValueInput input);
}

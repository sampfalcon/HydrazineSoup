package smartdispensers.mixin;

import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.vehicle.minecart.AbstractMinecart;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;
import smartdispensers.DispenserMinecartAccess;
import smartdispensers.DispenserMinecartHelper;

/**
 * Initializes, ticks, and activates Dispenser Minecarts via AbstractMinecart hooks.
 */
@Mixin(AbstractMinecart.class)
public abstract class AbstractMinecartMixin {
	@Inject(method = "createMinecart", at = @At("RETURN"))
	private static <T extends AbstractMinecart> void smartdispensers$onCreateMinecart(
			Level level,
			double x,
			double y,
			double z,
			EntityType<T> type,
			EntitySpawnReason reason,
			ItemStack stack,
			Player player,
			CallbackInfoReturnable<T> cir) {
		T cart = cir.getReturnValue();
		if (cart instanceof DispenserMinecartAccess access && DispenserMinecartHelper.isDispenserMinecartItem(stack)) {
			access.smart_dispensers$initializeDispenserMinecart();
		}
	}

	@Inject(method = "activateMinecart", at = @At("HEAD"))
	private void smartdispensers$onActivate(ServerLevel level, int x, int y, int z, boolean powered, CallbackInfo ci) {
		if (this instanceof DispenserMinecartAccess access && access.smart_dispensers$isDispenserMinecart()) {
			access.smart_dispensers$onActivate(level, new BlockPos(x, y, z), powered);
		}
	}

	@Inject(method = "tick", at = @At("TAIL"))
	private void smartdispensers$onTick(CallbackInfo ci) {
		if (this instanceof DispenserMinecartAccess access && access.smart_dispensers$isDispenserMinecart()) {
			access.smart_dispensers$onTick();
		}
	}
}

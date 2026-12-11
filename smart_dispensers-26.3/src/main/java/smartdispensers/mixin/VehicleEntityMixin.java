package smartdispensers.mixin;

import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.vehicle.VehicleEntity;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.gamerules.GameRules;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import smartdispensers.DispenserMinecartAccess;
import smartdispensers.DispenserMinecartHelper;

/**
 * Drops the custom Minecart with Dispenser item when a Dispenser Minecart is broken.
 */
@Mixin(VehicleEntity.class)
public abstract class VehicleEntityMixin {
	@Inject(method = "destroy(Lnet/minecraft/server/level/ServerLevel;Lnet/minecraft/world/item/Item;)V", at = @At("HEAD"), cancellable = true)
	private void smartdispensers$dropCustomMinecart(ServerLevel level, Item dropItem, CallbackInfo ci) {
		if (!(this instanceof DispenserMinecartAccess access) || !access.smart_dispensers$isDispenserMinecart()) {
			return;
		}
		VehicleEntity self = (VehicleEntity) (Object) this;
		self.kill(level);
		if (level.getGameRules().get(GameRules.ENTITY_DROPS)) {
			ItemStack drop = DispenserMinecartHelper.createItemStack(self.getCustomName());
			self.spawnAtLocation(level, drop);
		}
		ci.cancel();
	}
}

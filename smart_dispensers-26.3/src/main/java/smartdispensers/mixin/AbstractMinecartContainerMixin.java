package smartdispensers.mixin;

import net.minecraft.world.entity.vehicle.minecart.AbstractMinecartContainer;
import net.minecraft.world.level.storage.ValueInput;
import net.minecraft.world.level.storage.ValueOutput;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import smartdispensers.DispenserMinecartAccess;

/**
 * Persists Dispenser Minecart state in world save data.
 */
@Mixin(AbstractMinecartContainer.class)
public abstract class AbstractMinecartContainerMixin {
	@Inject(method = "addAdditionalSaveData", at = @At("TAIL"))
	private void smartdispensers$save(ValueOutput output, CallbackInfo ci) {
		if (this instanceof DispenserMinecartAccess access) {
			access.smart_dispensers$save(output);
		}
	}

	@Inject(method = "readAdditionalSaveData", at = @At("TAIL"))
	private void smartdispensers$load(ValueInput input, CallbackInfo ci) {
		if (this instanceof DispenserMinecartAccess access) {
			access.smart_dispensers$load(input);
		}
	}
}

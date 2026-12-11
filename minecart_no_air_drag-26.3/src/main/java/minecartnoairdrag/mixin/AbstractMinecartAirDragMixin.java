package minecartnoairdrag.mixin;

import minecartnoairdrag.MinecartNoAirDragMod;
import net.minecraft.world.entity.vehicle.minecart.AbstractMinecart;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * Overrides off-rail airborne drag on all minecarts using the configured value.
 */
@Mixin(AbstractMinecart.class)
public abstract class AbstractMinecartAirDragMixin {
	@Inject(method = "getAirDrag", at = @At("HEAD"), cancellable = true)
	private void minecartnoairdrag$applyConfiguredAirDrag(CallbackInfoReturnable<Float> cir) {
		cir.setReturnValue(MinecartNoAirDragMod.getAirDrag());
	}
}

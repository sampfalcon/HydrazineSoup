package smartdispensers.mixin;

import net.minecraft.core.dispenser.DefaultDispenseItemBehavior;
import net.minecraft.core.dispenser.DispenseItemBehavior;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.DispenserBlock;
import net.minecraft.world.level.block.DropperBlock;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;
import smartdispensers.SmartDispenserBehaviors;

/**
 * Hooks DispenserBlock.getDispenseMethod to provide enhanced tool, crop, block placement,
 * mob combat, and breeding behaviors while leaving DropperBlock untouched.
 */
@Mixin(DispenserBlock.class)
public abstract class DispenserBlockMixin {
	@Shadow
	@Final
	private static DefaultDispenseItemBehavior DEFAULT_BEHAVIOR;

	@Inject(method = "getDispenseMethod", at = @At("HEAD"), cancellable = true)
	private void smartdispensers$resolveBehavior(
			Level level,
			ItemStack stack,
			CallbackInfoReturnable<DispenseItemBehavior> cir) {
		if ((Object) this instanceof DropperBlock) {
			return;
		}
		if (!(level instanceof ServerLevel serverLevel) || !stack.isItemEnabled(level.enabledFeatures())) {
			return;
		}
		DispenseItemBehavior registered = DispenserBlock.DISPENSER_REGISTRY.get(stack.getItem());
		DispenseItemBehavior resolved = SmartDispenserBehaviors.resolveForBlockDispenser(
				serverLevel,
				stack,
				registered,
				DEFAULT_BEHAVIOR
		);
		if (resolved != null) {
			cir.setReturnValue(resolved);
		}
	}
}

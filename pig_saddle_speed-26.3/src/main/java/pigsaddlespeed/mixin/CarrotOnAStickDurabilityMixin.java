package pigsaddlespeed.mixin;

import net.minecraft.core.Holder;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.component.PatchedDataComponentMap;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import pigsaddlespeed.PigSaddleSpeedMod;

import java.util.Optional;

@Mixin(ItemStack.class)
public abstract class CarrotOnAStickDurabilityMixin {
	@Unique
	private static final Identifier CARROT_ON_A_STICK_ID =
			Identifier.withDefaultNamespace("carrot_on_a_stick");

	@Shadow
	private int count;

	@Shadow
	@Final
	private Holder<Item> item;

	@Shadow
	@Final
	private PatchedDataComponentMap components;

	@Inject(
			method = "<init>(Lnet/minecraft/core/Holder;ILnet/minecraft/core/component/PatchedDataComponentMap;)V",
			at = @At("RETURN")
	)
	private void pig_saddle_speed$setCarrotOnAStickDurability(
			Holder<Item> itemHolder,
			int initialCount,
			PatchedDataComponentMap componentMap,
			CallbackInfo callbackInfo
	) {
		if (this.count <= 0 || this.item == null || this.components == null) {
			return;
		}
		if (!this.components.has(DataComponents.MAX_DAMAGE)) {
			return;
		}

		Optional<ResourceKey<Item>> key = this.item.unwrapKey();
		if (key.isEmpty() || !key.get().identifier().equals(CARROT_ON_A_STICK_ID)) {
			return;
		}

		ItemStack stack = (ItemStack) (Object) this;
		if (!stack.hasNonDefault(DataComponents.MAX_DAMAGE)) {
			stack.set(DataComponents.MAX_DAMAGE, PigSaddleSpeedMod.getCarrotOnAStickDurability());
		}
	}
}

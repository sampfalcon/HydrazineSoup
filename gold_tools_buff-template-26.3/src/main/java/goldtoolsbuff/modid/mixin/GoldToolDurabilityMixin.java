package goldtoolsbuff.modid.mixin;

import net.minecraft.core.Holder;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.component.PatchedDataComponentMap;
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

import java.util.Optional;

@Mixin(ItemStack.class)
public abstract class GoldToolDurabilityMixin {
	@Unique
	private static final int BUFFED_GOLD_DURABILITY = 300;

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
	private void gold_tools_buff$setGoldItemDurability(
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
		if (!isGoldDurabilityItem(this.item)) {
			return;
		}

		ItemStack stack = (ItemStack) (Object) this;
		if (!stack.hasNonDefault(DataComponents.MAX_DAMAGE)) {
			stack.set(DataComponents.MAX_DAMAGE, BUFFED_GOLD_DURABILITY);
		}
	}

	@Unique
	private static boolean isGoldDurabilityItem(Holder<Item> itemHolder) {
		Optional<ResourceKey<Item>> key = itemHolder.unwrapKey();
		if (key.isEmpty()) {
			return false;
		}
		String path = key.get().identifier().getPath();
		return path.startsWith("golden_") || path.startsWith("gold_");
	}
}

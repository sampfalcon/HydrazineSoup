package smartdispensers;

import net.minecraft.core.Direction;
import net.minecraft.core.component.DataComponents;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.world.Container;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.component.CustomData;
import net.minecraft.world.item.component.ItemLore;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.DispenserBlock;
import net.minecraft.world.level.block.entity.DispenserBlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.core.BlockPos;
import org.jetbrains.annotations.Nullable;

import java.util.List;

/**
 * Helper utilities and types for the vanilla-client-compatible Minecart with Dispenser.
 */
public final class DispenserMinecartHelper {
	public static final String CUSTOM_DATA_KEY = "smart_dispensers:dispenser_minecart";
	public static final String ENTITY_TAG = "smart_dispensers:dispenser_minecart";
	public static final int CONTAINER_SIZE = 9;
	public static final int COOLDOWN_TICKS = 4;

	private static final Component DEFAULT_NAME = Component.literal("Minecart with Dispenser")
			.withStyle(style -> style.withItalic(false));
	private static final ItemLore DEFAULT_LORE = new ItemLore(List.of(
			Component.literal("3x3 Dispenser on rails").withStyle(style -> style.withColor(0xAAAAAA).withItalic(false)),
			Component.literal("Sneak + Right-Click to rotate facing").withStyle(style -> style.withColor(0xAAAAAA).withItalic(false))
	));

	private DispenserMinecartHelper() {
	}

	public enum FacingMode {
		AUTO_FORWARD("Auto (Forward)", null),
		NORTH("North", Direction.NORTH),
		EAST("East", Direction.EAST),
		SOUTH("South", Direction.SOUTH),
		WEST("West", Direction.WEST),
		UP("Up", Direction.UP),
		DOWN("Down", Direction.DOWN);

		private final String label;
		private final @Nullable Direction fixedDirection;

		FacingMode(String label, @Nullable Direction fixedDirection) {
			this.label = label;
			this.fixedDirection = fixedDirection;
		}

		public String getLabel() {
			return this.label;
		}

		public Direction resolveDirection(Direction lastHorizontalDir) {
			return this.fixedDirection != null ? this.fixedDirection : lastHorizontalDir;
		}

		public FacingMode next() {
			FacingMode[] values = values();
			return values[(this.ordinal() + 1) % values.length];
		}

		public static FacingMode fromName(String name) {
			for (FacingMode mode : values()) {
				if (mode.name().equalsIgnoreCase(name)) {
					return mode;
				}
			}
			return AUTO_FORWARD;
		}
	}

	public static boolean isDispenserMinecartItem(ItemStack stack) {
		if (stack.isEmpty() || !stack.is(Items.CHEST_MINECART)) {
			return false;
		}
		CustomData data = stack.get(DataComponents.CUSTOM_DATA);
		if (data == null || data.isEmpty()) {
			return false;
		}
		return data.copyTag().getBooleanOr(CUSTOM_DATA_KEY, false);
	}

	public static ItemStack createItemStack(@Nullable Component customName) {
		ItemStack stack = new ItemStack(Items.CHEST_MINECART);
		CompoundTag tag = new CompoundTag();
		tag.putBoolean(CUSTOM_DATA_KEY, true);
		stack.set(DataComponents.CUSTOM_DATA, CustomData.of(tag));
		stack.set(DataComponents.CUSTOM_NAME, customName != null ? customName : DEFAULT_NAME);
		stack.set(DataComponents.LORE, DEFAULT_LORE);
		stack.set(DataComponents.ENCHANTMENT_GLINT_OVERRIDE, true);
		return stack;
	}

	public static int getRandomNonEmptySlot(Container container, net.minecraft.util.RandomSource random) {
		int chosen = -1;
		int count = 1;
		int size = container.getContainerSize();
		for (int i = 0; i < size; i++) {
			if (!container.getItem(i).isEmpty()) {
				if (random.nextInt(count++) == 0) {
					chosen = i;
				}
			}
		}
		return chosen;
	}

	/**
	 * Lightweight DispenserBlockEntity proxy delegating insertItem() remainders back into the minecart container.
	 */
	public static final class MinecartDispenserProxy extends DispenserBlockEntity {
		private final Container delegate;

		public MinecartDispenserProxy(BlockPos pos, BlockState state, Container delegate) {
			super(pos, state);
			this.delegate = delegate;
		}

		@Override
		public int getContainerSize() {
			return this.delegate.getContainerSize();
		}

		@Override
		public ItemStack getItem(int slot) {
			return this.delegate.getItem(slot);
		}

		@Override
		public void setItem(int slot, ItemStack stack) {
			this.delegate.setItem(slot, stack);
		}

		@Override
		public ItemStack insertItem(ItemStack stack) {
			int size = this.delegate.getContainerSize();
			ItemStack remaining = stack.copy();
			for (int i = 0; i < size && !remaining.isEmpty(); i++) {
				ItemStack existing = this.delegate.getItem(i);
				if (existing.isEmpty()) {
					this.delegate.setItem(i, remaining.copy());
					return ItemStack.EMPTY;
				}
				if (ItemStack.isSameItemSameComponents(existing, remaining) && existing.getCount() < existing.getMaxStackSize()) {
					int space = existing.getMaxStackSize() - existing.getCount();
					int moved = Math.min(space, remaining.getCount());
					existing.grow(moved);
					remaining.shrink(moved);
					this.delegate.setItem(i, existing);
				}
			}
			return remaining;
		}
	}

	public static BlockState getDisplayBlockState(Direction facing) {
		return Blocks.DISPENSER.defaultBlockState().setValue(DispenserBlock.FACING, facing);
	}
}

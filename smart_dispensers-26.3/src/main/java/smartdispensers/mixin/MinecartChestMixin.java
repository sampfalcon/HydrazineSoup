package smartdispensers.mixin;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.dispenser.BlockSource;
import net.minecraft.core.dispenser.DefaultDispenseItemBehavior;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.vehicle.minecart.MinecartChest;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.DispenserMenu;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.BaseRailBlock;
import net.minecraft.world.level.block.PoweredRailBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.storage.ValueInput;
import net.minecraft.world.level.storage.ValueOutput;
import net.minecraft.world.phys.Vec3;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;
import smartdispensers.DispenserMinecartAccess;
import smartdispensers.DispenserMinecartHelper;
import smartdispensers.SmartDispenserBehaviors;

import java.util.Optional;

/**
 * Turns a tagged MinecartChest into a 9-slot Minecart with Dispenser.
 */
@Mixin(MinecartChest.class)
public abstract class MinecartChestMixin implements DispenserMinecartAccess {
	@Unique
	private static final DefaultDispenseItemBehavior MINECART_DEFAULT_BEHAVIOR = new DefaultDispenseItemBehavior();
	@Unique
	private static final String TAG_IS_DISPENSER = "SmartDispenserMinecart";
	@Unique
	private static final String TAG_FACING_MODE = "DispenserFacingMode";
	@Unique
	private static final String TAG_LAST_DIR = "DispenserLastDir";

	@Unique
	private boolean smart_dispensers$isDispenserMinecart = false;
	@Unique
	private DispenserMinecartHelper.FacingMode smart_dispensers$facingMode = DispenserMinecartHelper.FacingMode.AUTO_FORWARD;
	@Unique
	private Direction smart_dispensers$lastHorizontalDir = Direction.NORTH;
	@Unique
	private int smart_dispensers$cooldown = 0;
	@Unique
	private boolean smart_dispensers$activatedThisTick = false;

	@Override
	public boolean smart_dispensers$isDispenserMinecart() {
		return this.smart_dispensers$isDispenserMinecart;
	}

	@Override
	public void smart_dispensers$initializeDispenserMinecart() {
		this.smart_dispensers$isDispenserMinecart = true;
		MinecartChest self = (MinecartChest) (Object) this;
		self.addTag(DispenserMinecartHelper.ENTITY_TAG);
		self.setCustomDisplayBlockState(Optional.of(
				DispenserMinecartHelper.getDisplayBlockState(this.smart_dispensers$resolveFacing())));
	}

	@Override
	public void smart_dispensers$save(ValueOutput output) {
		if (!this.smart_dispensers$isDispenserMinecart) {
			return;
		}
		output.putBoolean(TAG_IS_DISPENSER, true);
		output.putString(TAG_FACING_MODE, this.smart_dispensers$facingMode.name());
		output.putString(TAG_LAST_DIR, this.smart_dispensers$lastHorizontalDir.getName());
	}

	@Override
	public void smart_dispensers$load(ValueInput input) {
		if (input.getBooleanOr(TAG_IS_DISPENSER, false)) {
			this.smart_dispensers$isDispenserMinecart = true;
			this.smart_dispensers$facingMode = DispenserMinecartHelper.FacingMode.fromName(
					input.getStringOr(TAG_FACING_MODE, DispenserMinecartHelper.FacingMode.AUTO_FORWARD.name()));
			Direction loadedDir = Direction.byName(input.getStringOr(TAG_LAST_DIR, Direction.NORTH.getName()));
			if (loadedDir != null && loadedDir.getAxis().isHorizontal()) {
				this.smart_dispensers$lastHorizontalDir = loadedDir;
			}
		}
	}

	@Override
	public void smart_dispensers$onActivate(ServerLevel level, BlockPos railPos, boolean powered) {
		if (!this.smart_dispensers$isDispenserMinecart || !powered) {
			return;
		}
		this.smart_dispensers$activatedThisTick = true;
		if (this.smart_dispensers$cooldown > 0) {
			return;
		}

		MinecartChest self = (MinecartChest) (Object) this;
		Direction facing = this.smart_dispensers$resolveFacing();
		BlockState dispenserState = DispenserMinecartHelper.getDisplayBlockState(facing);
		DispenserMinecartHelper.MinecartDispenserProxy proxy =
				new DispenserMinecartHelper.MinecartDispenserProxy(railPos, dispenserState, self);
		BlockSource source = new BlockSource(level, railPos, dispenserState, proxy);

		int slot = DispenserMinecartHelper.getRandomNonEmptySlot(self, level.getRandom());
		if (slot < 0) {
			level.levelEvent(1001, railPos, 0);
		} else {
			ItemStack original = self.getItem(slot);
			ItemStack updated = SmartDispenserBehaviors.dispenseFromMinecart(source, original, MINECART_DEFAULT_BEHAVIOR);
			self.setItem(slot, updated);
		}
		this.smart_dispensers$cooldown = DispenserMinecartHelper.COOLDOWN_TICKS;
	}

	@Override
	public void smart_dispensers$onTick() {
		if (!this.smart_dispensers$isDispenserMinecart) {
			return;
		}
		MinecartChest self = (MinecartChest) (Object) this;
		if (!(self.level() instanceof ServerLevel level)) {
			this.smart_dispensers$activatedThisTick = false;
			return;
		}

		Vec3 delta = self.getDeltaMovement();
		if (delta.horizontalDistanceSqr() > 1.0E-4D) {
			Direction movedDir = Direction.getApproximateNearest(delta.x, 0.0D, delta.z);
			if (movedDir.getAxis().isHorizontal()) {
				this.smart_dispensers$lastHorizontalDir = movedDir;
			}
		}

		Direction resolvedFacing = this.smart_dispensers$resolveFacing();
		BlockState desiredDisplay = DispenserMinecartHelper.getDisplayBlockState(resolvedFacing);
		if (!self.getDisplayBlockState().equals(desiredDisplay)) {
			self.setCustomDisplayBlockState(Optional.of(desiredDisplay));
		}

		if (this.smart_dispensers$cooldown > 0) {
			this.smart_dispensers$cooldown--;
		}

		if (!this.smart_dispensers$activatedThisTick && this.smart_dispensers$cooldown <= 0) {
			BlockPos railPos = self.getCurrentBlockPosOrRailBelow();
			BlockState railState = level.getBlockState(railPos);
			boolean onRail = BaseRailBlock.isRail(railState);
			boolean movingOrPowered = delta.horizontalDistanceSqr() > 1.0E-4D
					|| (railState.getBlock() instanceof PoweredRailBlock && railState.getValue(PoweredRailBlock.POWERED));

			if (onRail && movingOrPowered) {
				BlockPos originPos = self.blockPosition();
				DispenserMinecartHelper.MinecartDispenserProxy proxy =
						new DispenserMinecartHelper.MinecartDispenserProxy(originPos, desiredDisplay, self);
				BlockSource source = new BlockSource(level, originPos, desiredDisplay, proxy);

				int startSlot = level.getRandom().nextInt(DispenserMinecartHelper.CONTAINER_SIZE);
				for (int offset = 0; offset < DispenserMinecartHelper.CONTAINER_SIZE; offset++) {
					final int slot = (startSlot + offset) % DispenserMinecartHelper.CONTAINER_SIZE;
					ItemStack stack = self.getItem(slot);
					if (stack.isEmpty()) {
						continue;
					}
					if (SmartDispenserBehaviors.trySilentMinecartAutomation(source, stack, updated -> self.setItem(slot, updated))) {
						this.smart_dispensers$cooldown = DispenserMinecartHelper.COOLDOWN_TICKS;
						break;
					}
				}
			}
		}

		this.smart_dispensers$activatedThisTick = false;
	}

	@Unique
	private Direction smart_dispensers$resolveFacing() {
		return this.smart_dispensers$facingMode.resolveDirection(this.smart_dispensers$lastHorizontalDir);
	}

	@Inject(method = "getContainerSize", at = @At("HEAD"), cancellable = true)
	private void smartdispensers$dispenserSize(CallbackInfoReturnable<Integer> cir) {
		if (this.smart_dispensers$isDispenserMinecart) {
			cir.setReturnValue(DispenserMinecartHelper.CONTAINER_SIZE);
		}
	}

	@Inject(method = "createMenu", at = @At("HEAD"), cancellable = true)
	private void smartdispensers$dispenserMenu(int syncId, Inventory playerInventory, CallbackInfoReturnable<AbstractContainerMenu> cir) {
		if (this.smart_dispensers$isDispenserMinecart) {
			MinecartChest self = (MinecartChest) (Object) this;
			cir.setReturnValue(new DispenserMenu(syncId, playerInventory, self));
		}
	}

	@Inject(method = "getPickResult", at = @At("HEAD"), cancellable = true)
	private void smartdispensers$dispenserPickResult(CallbackInfoReturnable<ItemStack> cir) {
		if (this.smart_dispensers$isDispenserMinecart) {
			MinecartChest self = (MinecartChest) (Object) this;
			cir.setReturnValue(DispenserMinecartHelper.createItemStack(self.getCustomName()));
		}
	}

	@Inject(method = "interact", at = @At("HEAD"), cancellable = true)
	private void smartdispensers$rotateOnSneakInteract(
			Player player,
			InteractionHand hand,
			Vec3 hitPos,
			CallbackInfoReturnable<InteractionResult> cir) {
		if (!this.smart_dispensers$isDispenserMinecart || !player.isShiftKeyDown()) {
			return;
		}
		if (!player.level().isClientSide()) {
			this.smart_dispensers$facingMode = this.smart_dispensers$facingMode.next();
			MinecartChest self = (MinecartChest) (Object) this;
			self.setCustomDisplayBlockState(Optional.of(
					DispenserMinecartHelper.getDisplayBlockState(this.smart_dispensers$resolveFacing())));
			player.sendOverlayMessage(Component.literal(
					"Dispenser Minecart Facing: " + this.smart_dispensers$facingMode.getLabel()));
		}
		cir.setReturnValue(InteractionResult.SUCCESS);
	}
}

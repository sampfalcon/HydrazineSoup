package smartdispensers;

import com.mojang.authlib.GameProfile;
import net.fabricmc.fabric.api.entity.FakePlayer;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.Holder;
import net.minecraft.core.dispenser.BlockSource;
import net.minecraft.core.dispenser.DefaultDispenseItemBehavior;
import net.minecraft.core.dispenser.DispenseItemBehavior;
import net.minecraft.core.dispenser.OptionalDispenseItemBehavior;
import net.minecraft.core.registries.Registries;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.tags.BlockTags;
import net.minecraft.tags.ItemTags;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.EquipmentSlotGroup;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.animal.Animal;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.context.DirectionalPlaceContext;
import net.minecraft.world.item.enchantment.Enchantment;
import net.minecraft.world.item.enchantment.EnchantmentHelper;
import net.minecraft.world.item.enchantment.Enchantments;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.CaveVines;
import net.minecraft.world.level.block.CocoaBlock;
import net.minecraft.world.level.block.CropBlock;
import net.minecraft.world.level.block.DispenserBlock;
import net.minecraft.world.level.block.LiquidBlock;
import net.minecraft.world.level.block.NetherWartBlock;
import net.minecraft.world.level.block.SweetBerryBushBlock;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.BrushableBlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.gameevent.GameEvent;
import net.minecraft.world.phys.AABB;
import org.jetbrains.annotations.Nullable;

import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

/**
 * Automation behaviors for Dispensers and Minecarts with Dispenser.
 * Preserves tool/weapon durability, respects enchantments, places blocks instead of dropping them,
 * and leaves Droppers untouched.
 */
public final class SmartDispenserBehaviors {
	private static final GameProfile DISPENSER_PROFILE = new GameProfile(
			UUID.nameUUIDFromBytes("smart_dispensers:dispenser".getBytes(StandardCharsets.UTF_8)),
			"[Dispenser]"
	);

	private static final DispenseItemBehavior MINING_TOOL_BEHAVIOR = new AutomationDispenseBehavior() {
		@Override
		protected boolean runAction(BlockSource source, ItemStack stack, boolean protectRails) {
			return tryMineBlock(source, stack, protectRails, false);
		}
	};

	private static final DispenseItemBehavior HOE_BEHAVIOR = new AutomationDispenseBehavior() {
		@Override
		protected boolean runAction(BlockSource source, ItemStack stack, boolean protectRails) {
			return tryHoeAction(source, stack, protectRails);
		}
	};

	private static final DispenseItemBehavior SWORD_BEHAVIOR = new AutomationDispenseBehavior() {
		@Override
		protected boolean runAction(BlockSource source, ItemStack stack, boolean protectRails) {
			return tryAttackMobs(source, stack);
		}
	};

	private static final DispenseItemBehavior SMART_NON_REGISTRY_BEHAVIOR = new AutomationDispenseBehavior() {
		@Override
		protected boolean runAction(BlockSource source, ItemStack stack, boolean protectRails) {
			if (tryBreedAnimals(source, stack)) {
				return true;
			}
			if (stack.getItem() instanceof BlockItem blockItem) {
				return tryPlaceBlock(source, blockItem, stack);
			}
			return false;
		}
	};

	private SmartDispenserBehaviors() {
	}

	/**
	 * Resolves the enhanced dispenser behavior for a block Dispenser (Droppers override getDispenseMethod separately).
	 */
	public static @Nullable DispenseItemBehavior resolveForBlockDispenser(
			ServerLevel level,
			ItemStack stack,
			@Nullable DispenseItemBehavior vanillaRegistered,
			DispenseItemBehavior defaultBehavior
	) {
		if (vanillaRegistered != null && vanillaRegistered != defaultBehavior) {
			return wrapVanillaBehavior(vanillaRegistered, stack);
		}
		if (isMiningTool(stack)) {
			return MINING_TOOL_BEHAVIOR;
		}
		if (stack.is(ItemTags.HOES)) {
			return HOE_BEHAVIOR;
		}
		if (stack.is(ItemTags.SWORDS)) {
			return SWORD_BEHAVIOR;
		}
		// Handle breeding food and BlockItem placement without falling back to dropping BlockItems.
		if (stack.getItem() instanceof BlockItem) {
			return SMART_NON_REGISTRY_BEHAVIOR;
		}
		return new BreederOrDefaultBehavior(defaultBehavior);
	}

	/**
	 * Runs full dispenser logic for a Minecart with Dispenser when triggered by a powered Activator Rail.
	 */
	public static ItemStack dispenseFromMinecart(
			BlockSource source,
			ItemStack stack,
			DispenseItemBehavior defaultBehavior
	) {
		DispenseItemBehavior vanilla = DispenserBlock.DISPENSER_REGISTRY.get(stack.getItem());
		if (vanilla != null && vanilla != defaultBehavior) {
			return wrapVanillaBehavior(vanilla, stack).dispense(source, stack);
		}
		if (isMiningTool(stack)) {
			return new AutomationDispenseBehavior() {
				@Override
				protected boolean runAction(BlockSource s, ItemStack st, boolean protectRails) {
					return tryMineBlock(s, st, protectRails, false);
				}
			}.runProtected(source, stack, true);
		}
		if (stack.is(ItemTags.HOES)) {
			return new AutomationDispenseBehavior() {
				@Override
				protected boolean runAction(BlockSource s, ItemStack st, boolean protectRails) {
					return tryHoeAction(s, st, protectRails);
				}
			}.runProtected(source, stack, true);
		}
		if (stack.is(ItemTags.SWORDS)) {
			return new AutomationDispenseBehavior() {
				@Override
				protected boolean runAction(BlockSource s, ItemStack st, boolean protectRails) {
					return tryAttackMobs(s, st);
				}
			}.runProtected(source, stack, true);
		}
		if (stack.getItem() instanceof BlockItem) {
			return new AutomationDispenseBehavior() {
				@Override
				protected boolean runAction(BlockSource s, ItemStack st, boolean protectRails) {
					if (tryBreedAnimals(s, st)) {
						return true;
					}
					return st.getItem() instanceof BlockItem bi && tryPlaceBlock(s, bi, st);
				}
			}.runProtected(source, stack, true);
		}
		return new BreederOrDefaultBehavior(defaultBehavior).dispense(source, stack);
	}

	/**
	 * Silently tries an automation action for a rolling Minecart with Dispenser (does not fire projectiles/TNT/buckets).
	 */
	public static boolean trySilentMinecartAutomation(BlockSource source, ItemStack stack, java.util.function.Consumer<ItemStack> updateSlot) {
		if (stack.isEmpty()) {
			return false;
		}
		if (stack.is(Items.SHEARS)) {
			ItemStack copy = stack.copy();
			DispenseItemBehavior shearsBehavior = DispenserBlock.DISPENSER_REGISTRY.get(Items.SHEARS);
			if (shearsBehavior != null) {
				shearsBehavior.dispense(source, copy);
				if (shearsBehavior instanceof OptionalDispenseItemBehavior opt && opt.isSuccess()) {
					return true;
				}
			}
			return tryMineBlock(source, stack, true, true);
		}
		if (stack.is(Items.BRUSH)) {
			ItemStack copy = stack.copy();
			DispenseItemBehavior brushBehavior = DispenserBlock.DISPENSER_REGISTRY.get(Items.BRUSH);
			if (brushBehavior != null) {
				brushBehavior.dispense(source, copy);
				if (brushBehavior instanceof OptionalDispenseItemBehavior opt && opt.isSuccess()) {
					return true;
				}
			}
			return tryBrushBlock(source, stack);
		}
		if (stack.is(Items.BONE_MEAL)) {
			DispenseItemBehavior bonemealBehavior = DispenserBlock.DISPENSER_REGISTRY.get(Items.BONE_MEAL);
			if (bonemealBehavior != null) {
				ItemStack result = bonemealBehavior.dispense(source, stack);
				if (bonemealBehavior instanceof OptionalDispenseItemBehavior opt && opt.isSuccess()) {
					updateSlot.accept(result);
					return true;
				}
			}
			return false;
		}
		if (isMiningTool(stack)) {
			return tryMineBlock(source, stack, true, false);
		}
		if (stack.is(ItemTags.HOES)) {
			return tryHoeAction(source, stack, true);
		}
		if (stack.is(ItemTags.SWORDS)) {
			return tryAttackMobs(source, stack);
		}
		if (tryBreedAnimals(source, stack)) {
			updateSlot.accept(stack);
			return true;
		}
		// Only auto-place blocks not registered in vanilla DISPENSER_REGISTRY (skip TNT, Shulker Boxes, Skulls, etc.).
		if (stack.getItem() instanceof BlockItem blockItem && !DispenserBlock.DISPENSER_REGISTRY.containsKey(blockItem)) {
			if (tryPlaceBlock(source, blockItem, stack)) {
				updateSlot.accept(stack);
				return true;
			}
		}
		return false;
	}

	private static boolean isMiningTool(ItemStack stack) {
		return stack.is(ItemTags.PICKAXES) || stack.is(ItemTags.AXES) || stack.is(ItemTags.SHOVELS);
	}

	private static DispenseItemBehavior wrapVanillaBehavior(DispenseItemBehavior vanilla, ItemStack original) {
		return (source, stack) -> {
			ItemStack working = stack.isDamageableItem() ? stack.copy() : stack;
			ItemStack result = vanilla.dispense(source, working);
			boolean vanillaSucceeded = !(vanilla instanceof OptionalDispenseItemBehavior opt) || opt.isSuccess();

			if (!vanillaSucceeded) {
				if (stack.is(Items.SHEARS)) {
					if (tryMineBlock(source, stack, false, true)) {
						playSuccessEffects(source);
						return stack;
					}
				} else if (stack.is(Items.BRUSH)) {
					if (tryBrushBlock(source, stack)) {
						playSuccessEffects(source);
						return stack;
					}
				}
			}

			// Never consume durability from tools inside Dispensers.
			if (stack.isDamageableItem()) {
				return stack;
			}
			return result;
		};
	}

	private static void playSuccessEffects(BlockSource source) {
		source.level().levelEvent(1000, source.pos(), 0);
		Direction facing = source.state().getValue(DispenserBlock.FACING);
		source.level().levelEvent(2000, source.pos(), facing.get3DDataValue());
	}

	private static void playFailEffects(BlockSource source) {
		source.level().levelEvent(1001, source.pos(), 0);
	}

	private static boolean tryMineBlock(BlockSource source, ItemStack tool, boolean protectRails, boolean shearsOnly) {
		ServerLevel level = source.level();
		Direction facing = source.state().getValue(DispenserBlock.FACING);
		BlockPos targetPos = source.pos().relative(facing);
		BlockState state = level.getBlockState(targetPos);

		if (state.isAir() || state.getBlock() instanceof LiquidBlock) {
			return false;
		}
		if (protectRails && state.is(BlockTags.RAILS)) {
			return false;
		}
		if (state.getDestroySpeed(level, targetPos) < 0.0F) {
			return false;
		}

		if (shearsOnly) {
			boolean shearable = state.is(BlockTags.LEAVES)
					|| state.is(Blocks.COBWEB)
					|| state.is(BlockTags.WOOL)
					|| tool.isCorrectToolForDrops(state)
					|| state.is(BlockTags.REPLACEABLE_BY_TREES);
			if (!shearable) {
				return false;
			}
		} else if (state.requiresCorrectToolForDrops() && !tool.isCorrectToolForDrops(state)) {
			return false;
		}

		BlockEntity blockEntity = state.hasBlockEntity() ? level.getBlockEntity(targetPos) : null;
		breakBlockWithTool(level, targetPos, state, blockEntity, tool);
		return true;
	}

	private static void breakBlockWithTool(
			ServerLevel level,
			BlockPos targetPos,
			BlockState state,
			@Nullable BlockEntity blockEntity,
			ItemStack tool) {
		FakePlayer fakePlayer = FakePlayer.get(level, DISPENSER_PROFILE);
		ItemStack toolCopy = tool.copy();
		Block.dropResources(state, level, targetPos, blockEntity, fakePlayer, toolCopy);
		state.spawnAfterBreak(level, targetPos, toolCopy, true);
		level.destroyBlock(targetPos, false, fakePlayer);
	}

	private static boolean tryHoeAction(BlockSource source, ItemStack hoe, boolean protectRails) {
		ServerLevel level = source.level();
		Direction facing = source.state().getValue(DispenserBlock.FACING);
		BlockPos targetPos = source.pos().relative(facing);
		BlockState state = level.getBlockState(targetPos);

		if (protectRails && state.is(BlockTags.RAILS)) {
			return false;
		}

		// 1. Mature crops -> harvest & replant 1 seed/crop automatically
		if (tryHarvestAndReplantCrop(level, targetPos, state, hoe)) {
			return true;
		}

		// 2. Berry bushes & Glow berries -> pick berries without breaking plant
		if (state.getBlock() instanceof SweetBerryBushBlock && state.getValue(SweetBerryBushBlock.AGE) >= SweetBerryBushBlock.MAX_AGE) {
			int count = 2 + level.getRandom().nextInt(2);
			Block.popResource(level, targetPos, new ItemStack(Items.SWEET_BERRIES, count));
			level.playSound(null, targetPos, SoundEvents.SWEET_BERRY_BUSH_PICK_BERRIES, SoundSource.BLOCKS, 1.0F, 0.8F + level.getRandom().nextFloat() * 0.4F);
			BlockState reset = state.setValue(SweetBerryBushBlock.AGE, 1);
			level.setBlock(targetPos, reset, Block.UPDATE_CLIENTS);
			level.gameEvent(GameEvent.BLOCK_CHANGE, targetPos, GameEvent.Context.of(reset));
			return true;
		}
		if (state.hasProperty(CaveVines.BERRIES) && state.getValue(CaveVines.BERRIES)) {
			return CaveVines.use(null, state, level, targetPos).consumesAction();
		}

		// 3. Till soil directly in front (or block below target air space)
		if (tryTillPos(level, targetPos)) {
			return true;
		}
		if (state.isAir() && tryTillPos(level, targetPos.below())) {
			return true;
		}

		// 4. Break hoe-specialty blocks (moss, sculk, hay bale, leaves, sponge, target, etc.)
		if (!state.isAir() && !(state.getBlock() instanceof LiquidBlock)
				&& state.getDestroySpeed(level, targetPos) >= 0.0F
				&& hoe.isCorrectToolForDrops(state)) {
			BlockEntity be = state.hasBlockEntity() ? level.getBlockEntity(targetPos) : null;
			breakBlockWithTool(level, targetPos, state, be, hoe);
			return true;
		}

		return false;
	}

	private static boolean tryHarvestAndReplantCrop(ServerLevel level, BlockPos pos, BlockState state, ItemStack hoe) {
		BlockState replantedState = null;
		if (state.getBlock() instanceof CropBlock crop) {
			if (!crop.isMaxAge(state)) {
				return false;
			}
			replantedState = crop.getStateForAge(0);
		} else if (state.getBlock() instanceof NetherWartBlock) {
			if (state.getValue(NetherWartBlock.AGE) < NetherWartBlock.MAX_AGE) {
				return false;
			}
			replantedState = state.setValue(NetherWartBlock.AGE, 0);
		} else if (state.getBlock() instanceof CocoaBlock) {
			if (state.getValue(CocoaBlock.AGE) < CocoaBlock.MAX_AGE) {
				return false;
			}
			replantedState = state.setValue(CocoaBlock.AGE, 0);
		} else {
			return false;
		}

		FakePlayer fakePlayer = FakePlayer.get(level, DISPENSER_PROFILE);
		List<ItemStack> drops = Block.getDrops(state, level, pos, null, fakePlayer, hoe.copy());
		Item replantItem = state.getCloneItemStack(level, pos, false).getItem();

		boolean consumedSeed = false;
		for (ItemStack drop : drops) {
			if (!consumedSeed && !drop.isEmpty() && drop.is(replantItem)) {
				drop.shrink(1);
				consumedSeed = true;
			}
			if (!drop.isEmpty()) {
				Block.popResource(level, pos, drop);
			}
		}

		level.levelEvent(2001, pos, Block.getId(state));
		if (consumedSeed && replantedState.canSurvive(level, pos)) {
			level.setBlock(pos, replantedState, Block.UPDATE_ALL);
			level.gameEvent(GameEvent.BLOCK_CHANGE, pos, GameEvent.Context.of(replantedState));
		} else {
			level.removeBlock(pos, false);
			level.gameEvent(GameEvent.BLOCK_DESTROY, pos, GameEvent.Context.of(state));
		}
		return true;
	}

	private static boolean tryTillPos(ServerLevel level, BlockPos pos) {
		BlockState state = level.getBlockState(pos);
		if (!level.isEmptyBlock(pos.above())) {
			return false;
		}
		if (state.is(Blocks.GRASS_BLOCK) || state.is(Blocks.DIRT) || state.is(Blocks.DIRT_PATH)) {
			BlockState farmland = Blocks.FARMLAND.defaultBlockState();
			level.setBlock(pos, farmland, Block.UPDATE_ALL_IMMEDIATE);
			level.playSound(null, pos, SoundEvents.HOE_TILL.value(), SoundSource.BLOCKS, 1.0F, 1.0F);
			level.gameEvent(GameEvent.BLOCK_CHANGE, pos, GameEvent.Context.of(farmland));
			return true;
		}
		if (state.is(Blocks.COARSE_DIRT)) {
			BlockState dirt = Blocks.DIRT.defaultBlockState();
			level.setBlock(pos, dirt, Block.UPDATE_ALL_IMMEDIATE);
			level.playSound(null, pos, SoundEvents.HOE_TILL.value(), SoundSource.BLOCKS, 1.0F, 1.0F);
			level.gameEvent(GameEvent.BLOCK_CHANGE, pos, GameEvent.Context.of(dirt));
			return true;
		}
		if (state.is(Blocks.ROOTED_DIRT)) {
			BlockState dirt = Blocks.DIRT.defaultBlockState();
			level.setBlock(pos, dirt, Block.UPDATE_ALL_IMMEDIATE);
			Block.popResourceFromFace(level, pos, Direction.UP, new ItemStack(Items.HANGING_ROOTS));
			level.playSound(null, pos, SoundEvents.HOE_TILL.value(), SoundSource.BLOCKS, 1.0F, 1.0F);
			level.gameEvent(GameEvent.BLOCK_CHANGE, pos, GameEvent.Context.of(dirt));
			return true;
		}
		return false;
	}

	private static boolean tryAttackMobs(BlockSource source, ItemStack sword) {
		ServerLevel level = source.level();
		Direction facing = source.state().getValue(DispenserBlock.FACING);
		BlockPos targetPos = source.pos().relative(facing);
		AABB box = new AABB(targetPos);

		List<LivingEntity> targets = level.getEntitiesOfClass(
				LivingEntity.class,
				box,
				entity -> entity.isAlive() && !entity.isInvulnerable() && !(entity instanceof FakePlayer)
		);
		if (targets.isEmpty()) {
			return false;
		}

		FakePlayer fakePlayer = FakePlayer.get(level, DISPENSER_PROFILE);
		ItemStack swordCopy = sword.copy();
		fakePlayer.setPos(source.pos().getX() + 0.5D, source.pos().getY(), source.pos().getZ() + 0.5D);
		fakePlayer.setItemInHand(InteractionHand.MAIN_HAND, swordCopy);

		boolean hitAny = false;
		try {
			DamageSource damageSource = level.damageSources().playerAttack(fakePlayer);
			float baseDamage = getWeaponBaseDamage(swordCopy);

			LivingEntity primary = targets.getFirst();
			float primaryDamage = EnchantmentHelper.modifyDamage(level, swordCopy, primary, damageSource, baseDamage);
			if (primary.hurtServer(level, damageSource, primaryDamage)) {
				EnchantmentHelper.doPostAttackEffectsWithItemSource(level, primary, damageSource, swordCopy);
				hitAny = true;
			}

			if (targets.size() > 1) {
				int sweepingLevel = getSweepingEdgeLevel(level, swordCopy);
				if (sweepingLevel > 0) {
					float sweepingDamage = 1.0F + primaryDamage * ((float) sweepingLevel / (sweepingLevel + 1.0F));
					for (int i = 1; i < targets.size(); i++) {
						LivingEntity extra = targets.get(i);
						if (extra.hurtServer(level, damageSource, sweepingDamage)) {
							EnchantmentHelper.doPostAttackEffectsWithItemSource(level, extra, damageSource, swordCopy);
							hitAny = true;
						}
					}
				}
			}
		} finally {
			fakePlayer.setItemInHand(InteractionHand.MAIN_HAND, ItemStack.EMPTY);
		}
		return hitAny;
	}

	private static float getWeaponBaseDamage(ItemStack weapon) {
		final double[] total = { 1.0D };
		weapon.forEachModifier(EquipmentSlotGroup.MAINHAND, (attribute, modifier, display) -> {
			if (attribute.equals(Attributes.ATTACK_DAMAGE) && modifier.operation() == AttributeModifier.Operation.ADD_VALUE) {
				total[0] += modifier.amount();
			}
		});
		return (float) Math.max(1.0D, total[0]);
	}

	private static int getSweepingEdgeLevel(ServerLevel level, ItemStack weapon) {
		Optional<Holder.Reference<Enchantment>> holder = level.registryAccess()
				.lookupOrThrow(Registries.ENCHANTMENT)
				.get(Enchantments.SWEEPING_EDGE);
		return holder.map(ref -> EnchantmentHelper.getItemEnchantmentLevel(ref, weapon)).orElse(0);
	}

	private static boolean tryBreedAnimals(BlockSource source, ItemStack stack) {
		if (stack.isEmpty()) {
			return false;
		}
		ServerLevel level = source.level();
		Direction facing = source.state().getValue(DispenserBlock.FACING);
		BlockPos targetPos = source.pos().relative(facing);
		AABB box = new AABB(targetPos).inflate(0.75D);

		List<Animal> animals = level.getEntitiesOfClass(
				Animal.class,
				box,
				animal -> animal.isAlive() && !animal.isBaby() && animal.getAge() == 0 && animal.canFallInLove() && animal.isFood(stack)
		);
		if (animals.isEmpty()) {
			return false;
		}
		animals.getFirst().setInLove(null);
		stack.shrink(1);
		return true;
	}

	private static boolean tryPlaceBlock(BlockSource source, BlockItem blockItem, ItemStack stack) {
		ServerLevel level = source.level();
		Direction facing = source.state().getValue(DispenserBlock.FACING);
		BlockPos targetPos = source.pos().relative(facing);
		Direction clickFace = level.isEmptyBlock(targetPos.below()) ? facing : Direction.UP;
		return blockItem.place(new DirectionalPlaceContext(level, targetPos, facing, stack, clickFace)).consumesAction();
	}

	private static boolean tryBrushBlock(BlockSource source, ItemStack brush) {
		ServerLevel level = source.level();
		Direction facing = source.state().getValue(DispenserBlock.FACING);
		BlockPos targetPos = source.pos().relative(facing);
		if (!(level.getBlockEntity(targetPos) instanceof BrushableBlockEntity brushable)) {
			return false;
		}
		FakePlayer fakePlayer = FakePlayer.get(level, DISPENSER_PROFILE);
		return brushable.brush(level.getGameTime(), level, fakePlayer, facing.getOpposite(), brush.copy());
	}

	private abstract static class AutomationDispenseBehavior extends DefaultDispenseItemBehavior {
		protected abstract boolean runAction(BlockSource source, ItemStack stack, boolean protectRails);

		@Override
		protected ItemStack execute(BlockSource source, ItemStack stack) {
			return runProtected(source, stack, false);
		}

		public ItemStack runProtected(BlockSource source, ItemStack stack, boolean protectRails) {
			boolean ok = runAction(source, stack, protectRails);
			if (ok) {
				playSuccessEffects(source);
			} else {
				playFailEffects(source);
			}
			return stack;
		}

		@Override
		protected void playSound(BlockSource source) {
			// Handled explicitly in runProtected to avoid double-playing on fail/success.
		}

		@Override
		protected void playAnimation(BlockSource source, Direction direction) {
			// Handled explicitly in runProtected.
		}
	}

	private static final class BreederOrDefaultBehavior implements DispenseItemBehavior {
		private final DispenseItemBehavior defaultBehavior;

		private BreederOrDefaultBehavior(DispenseItemBehavior defaultBehavior) {
			this.defaultBehavior = defaultBehavior;
		}

		@Override
		public ItemStack dispense(BlockSource source, ItemStack stack) {
			if (tryBreedAnimals(source, stack)) {
				playSuccessEffects(source);
				return stack;
			}
			// If a matching animal is nearby (e.g. on breeding cooldown), hold the food instead of wasting it.
			ServerLevel level = source.level();
			Direction facing = source.state().getValue(DispenserBlock.FACING);
			BlockPos targetPos = source.pos().relative(facing);
			if (!level.getEntitiesOfClass(Animal.class, new AABB(targetPos).inflate(3.0D), a -> a.isAlive() && a.isFood(stack)).isEmpty()) {
				playFailEffects(source);
				return stack;
			}
			return this.defaultBehavior.dispense(source, stack);
		}
	}
}

package pigsaddlespeed.mixin;

import net.minecraft.core.Holder;
import net.minecraft.resources.Identifier;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.ai.attributes.Attribute;
import net.minecraft.world.entity.ai.attributes.AttributeInstance;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.animal.camel.Camel;
import net.minecraft.world.entity.animal.camel.CamelHusk;
import net.minecraft.world.entity.animal.equine.Donkey;
import net.minecraft.world.entity.animal.equine.Horse;
import net.minecraft.world.entity.animal.equine.Mule;
import net.minecraft.world.entity.animal.equine.SkeletonHorse;
import net.minecraft.world.entity.animal.equine.ZombieHorse;
import net.minecraft.world.entity.animal.happyghast.HappyGhast;
import net.minecraft.world.entity.animal.nautilus.Nautilus;
import net.minecraft.world.entity.animal.nautilus.ZombieNautilus;
import net.minecraft.world.entity.animal.pig.Pig;
import net.minecraft.world.entity.monster.Strider;
import net.minecraft.world.entity.player.Player;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import pigsaddlespeed.PigSaddleSpeedMod;
import pigsaddlespeed.PigSaddleSpeedMod.MountType;

@Mixin(Mob.class)
public abstract class SaddledMountSpeedMixin {
	private static final Identifier OTHER_MODIFIER_ID = modifierId(MountType.OTHER);

	@Inject(method = "tick", at = @At("TAIL"))
	private void pig_saddle_speed$updateSaddleSpeed(CallbackInfo callbackInfo) {
		Mob mob = (Mob) (Object) this;
		if (mob.level().isClientSide()) {
			return;
		}

		MountType mountType = getMountType(mob);
		if (mountType == null) {
			return;
		}

		boolean active = isEquippedForRiding(mob) && mob.getControllingPassenger() instanceof Player;
		double multiplier = PigSaddleSpeedMod.getMovementSpeedMultiplier(mountType);
		Identifier modifierId = modifierId(mountType);

		if (mob instanceof HappyGhast) {
			// HappyGhast scales both getRiddenInput and travelFlying by FLYING_SPEED, so use sqrt(multiplier)
			// for a linear ridden flight speed boost across the 1.0-10.0 config range.
			double flyingAmount = active && multiplier > 1.0 ? Math.sqrt(multiplier) - 1.0 : 0.0;
			syncModifier(mob, Attributes.FLYING_SPEED, modifierId, flyingAmount);
		}

		double movementAmount = active && multiplier > 1.0 ? multiplier - 1.0 : 0.0;
		syncModifier(mob, Attributes.MOVEMENT_SPEED, modifierId, movementAmount);
	}

	private static void syncModifier(
			Mob mob,
			Holder<Attribute> attribute,
			Identifier modifierId,
			double amount
	) {
		AttributeInstance instance = mob.getAttribute(attribute);
		if (instance == null) {
			return;
		}

		AttributeModifier existing = instance.getModifier(modifierId);
		if (amount <= 0.0) {
			if (existing != null) {
				instance.removeModifier(modifierId);
			}
			return;
		}

		if (existing == null || Double.compare(existing.amount(), amount) != 0) {
			if (existing != null) {
				instance.removeModifier(modifierId);
			}
			instance.addTransientModifier(new AttributeModifier(
					modifierId,
					amount,
					AttributeModifier.Operation.ADD_MULTIPLIED_TOTAL
			));
		}
	}

	private static boolean isEquippedForRiding(Mob mob) {
		if (mob instanceof HappyGhast) {
			// Happy Ghasts equip harnesses in EquipmentSlot.BODY rather than EquipmentSlot.SADDLE.
			return mob.isWearingBodyArmor();
		}
		return mob.isSaddled();
	}

	private static MountType getMountType(Mob mob) {
		if (mob instanceof Pig) {
			return MountType.PIG;
		} else if (mob instanceof Horse) {
			return MountType.HORSE;
		} else if (mob instanceof ZombieHorse) {
			return MountType.ZOMBIE_HORSE;
		} else if (mob instanceof SkeletonHorse) {
			return MountType.SKELETON_HORSE;
		} else if (mob instanceof Donkey) {
			return MountType.DONKEY;
		} else if (mob instanceof CamelHusk) {
			return MountType.CAMEL_HUSK;
		} else if (mob instanceof Camel) {
			return MountType.CAMEL;
		} else if (mob instanceof HappyGhast) {
			return MountType.HAPPY_GHAST;
		} else if (mob instanceof Mule) {
			return MountType.MULE;
		} else if (mob instanceof Strider) {
			return MountType.STRIDER;
		} else if (mob instanceof ZombieNautilus) {
			return MountType.ZOMBIE_NAUTILUS;
		} else if (mob instanceof Nautilus) {
			return MountType.NAUTILUS;
		} else if (mob.isSaddled() || hasModifier(mob, Attributes.MOVEMENT_SPEED, OTHER_MODIFIER_ID)) {
			return MountType.OTHER;
		}
		return null;
	}

	private static boolean hasModifier(Mob mob, Holder<Attribute> attribute, Identifier modifierId) {
		AttributeInstance instance = mob.getAttribute(attribute);
		return instance != null && instance.hasModifier(modifierId);
	}

	private static Identifier modifierId(MountType mountType) {
		return Identifier.fromNamespaceAndPath(
				PigSaddleSpeedMod.MOD_ID,
				"saddle_speed_" + mountType.getConfigName()
		);
	}
}

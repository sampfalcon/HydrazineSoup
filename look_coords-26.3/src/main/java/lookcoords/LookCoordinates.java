package lookcoords;

import com.mojang.brigadier.StringReader;
import com.mojang.brigadier.exceptions.CommandSyntaxException;
import com.mojang.brigadier.exceptions.SimpleCommandExceptionType;
import com.mojang.brigadier.suggestion.Suggestions;
import com.mojang.brigadier.suggestion.SuggestionsBuilder;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.commands.SharedSuggestionProvider;
import net.minecraft.commands.arguments.EntityAnchorArgument;
import net.minecraft.commands.arguments.coordinates.Coordinates;
import net.minecraft.commands.arguments.coordinates.Vec3Argument;
import net.minecraft.commands.arguments.coordinates.WorldCoordinate;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.SectionPos;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerChunkCache;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.level.material.FluidState;
import net.minecraft.world.level.material.Fluids;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec2;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.VoxelShape;

import java.util.ArrayList;
import java.util.Collection;
import java.util.Collections;
import java.util.concurrent.CompletableFuture;

/**
 * 3-axis coordinate expression supporting '!' (looked-at block/liquid via raycast),
 * '~' (source-relative), and absolute coordinates per axis.
 */
public final class LookCoordinates implements Coordinates {
	public static final char PREFIX_LOOK = '!';
	public static final double MAX_RAYCAST_DISTANCE = 2048.0D;
	public static final SharedSuggestionProvider.TextCoordinates SUGGESTION =
			new SharedSuggestionProvider.TextCoordinates("!", "!", "!");

	/**
	 * Builds coordinate tab-completion suggestions including '! ! !' alongside vanilla suggestions.
	 */
	public static CompletableFuture<Suggestions> suggestCoordinates(
			String remaining,
			Collection<SharedSuggestionProvider.TextCoordinates> baseSuggestions,
			SuggestionsBuilder builder,
			Commands.ParseFunction parseFn) {
		Collection<SharedSuggestionProvider.TextCoordinates> suggestions;
		if (!remaining.isEmpty() && remaining.charAt(0) == PREFIX_LOOK) {
			suggestions = Collections.singleton(SUGGESTION);
		} else {
			ArrayList<SharedSuggestionProvider.TextCoordinates> combined = new ArrayList<>(baseSuggestions.size() + 1);
			combined.addAll(baseSuggestions);
			combined.add(SUGGESTION);
			suggestions = combined;
		}
		return SharedSuggestionProvider.suggestCoordinates(
				remaining, suggestions, builder, Commands.createValidator(parseFn));
	}

	private static final SimpleCommandExceptionType ERROR_NO_LOOK_TARGET =
			new SimpleCommandExceptionType(Component.literal("No block or liquid in line of sight"));

	public enum AxisMode {
		ABSOLUTE,
		RELATIVE,
		LOOK
	}

	public record Axis(AxisMode mode, double value) {
		public double resolve(double relativeOrigin, double lookOrigin) {
			return switch (this.mode) {
				case ABSOLUTE -> this.value;
				case RELATIVE -> relativeOrigin + this.value;
				case LOOK -> lookOrigin + this.value;
			};
		}

		public boolean isRelative() {
			return this.mode == AxisMode.RELATIVE;
		}
	}

	private final Axis x;
	private final Axis y;
	private final Axis z;
	private final boolean intMode;

	public LookCoordinates(Axis x, Axis y, Axis z, boolean intMode) {
		this.x = x;
		this.y = y;
		this.z = z;
		this.intMode = intMode;
	}

	/**
	 * Peeks up to 3 whitespace-separated coordinate tokens without permanently advancing
	 * the reader, returning true if any of the 3 axes begins with '!'.
	 */
	public static boolean hasLookToken(StringReader reader) {
		int savedCursor = reader.getCursor();
		try {
			for (int i = 0; i < 3; i++) {
				if (!reader.canRead()) {
					return false;
				}
				char first = reader.peek();
				if (first == PREFIX_LOOK) {
					return true;
				}
				if (first == '^') {
					return false;
				}
				while (reader.canRead() && reader.peek() != ' ') {
					reader.skip();
				}
				if (i < 2) {
					if (!reader.canRead() || reader.peek() != ' ') {
						return false;
					}
					reader.skip();
				}
			}
			return false;
		} finally {
			reader.setCursor(savedCursor);
		}
	}

	public static LookCoordinates parse(StringReader reader, boolean intMode, boolean centerCorrect)
			throws CommandSyntaxException {
		int start = reader.getCursor();
		Axis x = parseAxis(reader, intMode, centerCorrect);
		if (!reader.canRead() || reader.peek() != ' ') {
			reader.setCursor(start);
			throw Vec3Argument.ERROR_NOT_COMPLETE.createWithContext(reader);
		}
		reader.skip();

		Axis y = parseAxis(reader, intMode, false);
		if (!reader.canRead() || reader.peek() != ' ') {
			reader.setCursor(start);
			throw Vec3Argument.ERROR_NOT_COMPLETE.createWithContext(reader);
		}
		reader.skip();

		Axis z = parseAxis(reader, intMode, centerCorrect);
		return new LookCoordinates(x, y, z, intMode);
	}

	private static Axis parseAxis(StringReader reader, boolean intMode, boolean centerCorrect)
			throws CommandSyntaxException {
		if (reader.canRead() && reader.peek() == '^') {
			throw Vec3Argument.ERROR_MIXED_TYPE.createWithContext(reader);
		}
		if (!reader.canRead()) {
			throw (intMode ? WorldCoordinate.ERROR_EXPECTED_INT : WorldCoordinate.ERROR_EXPECTED_DOUBLE)
					.createWithContext(reader);
		}

		char first = reader.peek();
		if (first == PREFIX_LOOK || first == '~') {
			AxisMode mode = first == PREFIX_LOOK ? AxisMode.LOOK : AxisMode.RELATIVE;
			reader.skip();
			if (mode == AxisMode.LOOK && reader.canRead(2) && reader.peek() == '+' && isNumberStart(reader.peek(1))) {
				reader.skip();
			}
			double offset = (reader.canRead() && reader.peek() != ' ') ? reader.readDouble() : 0.0D;
			return new Axis(mode, offset);
		}

		if (intMode) {
			int value = reader.readInt();
			return new Axis(AxisMode.ABSOLUTE, value);
		}

		int numStart = reader.getCursor();
		double value = (reader.canRead() && reader.peek() != ' ') ? reader.readDouble() : 0.0D;
		String raw = reader.getString().substring(numStart, reader.getCursor());
		if (!raw.contains(".") && centerCorrect) {
			value += 0.5D;
		}
		return new Axis(AxisMode.ABSOLUTE, value);
	}

	private static boolean isNumberStart(char c) {
		return (c >= '0' && c <= '9') || c == '.' || c == '-';
	}

	@Override
	public Vec3 getPosition(CommandSourceStack source) {
		Vec3 sourcePos = source.getPosition();
		BlockHitResult hit = raycastLookTarget(source);
		Vec3 lookOrigin = this.intMode ? Vec3.atLowerCornerOf(hit.getBlockPos()) : hit.getLocation();
		return new Vec3(
				this.x.resolve(sourcePos.x, lookOrigin.x),
				this.y.resolve(sourcePos.y, lookOrigin.y),
				this.z.resolve(sourcePos.z, lookOrigin.z)
		);
	}

	@Override
	public Vec2 getRotation(CommandSourceStack source) {
		Vec2 rot = source.getRotation();
		return new Vec2(
				(float) this.x.resolve(rot.x, rot.x),
				(float) this.y.resolve(rot.y, rot.y)
		);
	}

	@Override
	public boolean isXRelative() {
		return this.x.isRelative();
	}

	@Override
	public boolean isYRelative() {
		return this.y.isRelative();
	}

	@Override
	public boolean isZRelative() {
		return this.z.isRelative();
	}

	/**
	 * Raycasts from the source's eyes along its look direction through already-loaded chunks,
	 * stopping on any solid/outline block or fluid (water/lava).
	 */
	private static BlockHitResult raycastLookTarget(CommandSourceStack source) {
		ServerLevel level = source.getLevel();
		Vec3 from = EntityAnchorArgument.Anchor.EYES.apply(source);
		Vec3 dir = Vec3.directionFromRotation(source.getRotation());
		Vec3 to = from.add(dir.scale(MAX_RAYCAST_DISTANCE));

		Entity entity = source.getEntity();
		CollisionContext collisionContext = entity != null ? CollisionContext.of(entity) : CollisionContext.empty();
		ClipContext clipContext = new ClipContext(from, to, ClipContext.Block.OUTLINE, ClipContext.Fluid.ANY, collisionContext);
		ServerChunkCache chunkCache = level.getChunkSource();

		BlockHitResult result = BlockGetter.traverseBlocks(from, to, clipContext, (ctx, pos) -> {
			int chunkX = SectionPos.blockToSectionCoord(pos.getX());
			int chunkZ = SectionPos.blockToSectionCoord(pos.getZ());
			LevelChunk chunk = chunkCache.getChunkNow(chunkX, chunkZ);
			if (chunk == null) {
				// Stop at unloaded chunks instead of synchronously loading/generating chunks.
				return BlockHitResult.miss(Vec3.atCenterOf(pos), Direction.getApproximateNearest(dir.x, dir.y, dir.z), pos);
			}

			int y = pos.getY();
			if ((y > level.getMaxY() && dir.y >= 0.0D) || (y < level.getMinY() && dir.y <= 0.0D)) {
				return BlockHitResult.miss(Vec3.atCenterOf(pos), Direction.getApproximateNearest(dir.x, dir.y, dir.z), pos);
			}

			BlockState blockState = level.isInWorldBounds(pos) ? chunk.getBlockState(pos) : Blocks.AIR.defaultBlockState();
			FluidState fluidState = level.isInWorldBounds(pos) ? chunk.getFluidState(pos) : Fluids.EMPTY.defaultFluidState();

			VoxelShape blockShape = ctx.getBlockShape(blockState, level, pos);
			BlockHitResult blockHit = level.clipWithInteractionOverride(ctx.getFrom(), ctx.getTo(), pos, blockShape, blockState);

			VoxelShape fluidShape = ctx.getFluidShape(fluidState, level, pos);
			BlockHitResult fluidHit = fluidShape.clip(ctx.getFrom(), ctx.getTo(), pos);

			double blockDist = blockHit == null ? Double.MAX_VALUE : ctx.getFrom().distanceToSqr(blockHit.getLocation());
			double fluidDist = fluidHit == null ? Double.MAX_VALUE : ctx.getFrom().distanceToSqr(fluidHit.getLocation());
			return blockDist <= fluidDist ? blockHit : fluidHit;
		}, ctx -> BlockHitResult.miss(ctx.getTo(), Direction.getApproximateNearest(dir.x, dir.y, dir.z), BlockPos.containing(ctx.getTo())));

		if (result == null || result.getType() == HitResult.Type.MISS) {
			throw sneakyThrow(ERROR_NO_LOOK_TARGET.create());
		}
		return result;
	}

	@SuppressWarnings("unchecked")
	private static <T extends Throwable> RuntimeException sneakyThrow(Throwable throwable) throws T {
		throw (T) throwable;
	}
}

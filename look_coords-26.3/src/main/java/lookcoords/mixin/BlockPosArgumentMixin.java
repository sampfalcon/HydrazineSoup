package lookcoords.mixin;

import com.mojang.brigadier.StringReader;
import com.mojang.brigadier.context.CommandContext;
import com.mojang.brigadier.exceptions.CommandSyntaxException;
import com.mojang.brigadier.suggestion.Suggestions;
import com.mojang.brigadier.suggestion.SuggestionsBuilder;
import lookcoords.LookCoordinates;
import net.minecraft.commands.SharedSuggestionProvider;
import net.minecraft.commands.arguments.coordinates.BlockPosArgument;
import net.minecraft.commands.arguments.coordinates.Coordinates;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import java.util.concurrent.CompletableFuture;

/**
 * Adds 3-token '!' look-target parsing and suggestions to BlockPosArgument.
 */
@Mixin(BlockPosArgument.class)
public abstract class BlockPosArgumentMixin {
	@Shadow
	public abstract Coordinates parse(StringReader reader) throws CommandSyntaxException;

	@Inject(method = "parse(Lcom/mojang/brigadier/StringReader;)Lnet/minecraft/commands/arguments/coordinates/Coordinates;", at = @At("HEAD"), cancellable = true)
	private void lookcoords$parseLookPos(StringReader reader, CallbackInfoReturnable<Coordinates> cir)
			throws CommandSyntaxException {
		if (LookCoordinates.hasLookToken(reader)) {
			cir.setReturnValue(LookCoordinates.parse(reader, true, false));
		}
	}

	@Inject(method = "listSuggestions", at = @At("HEAD"), cancellable = true)
	private <S> void lookcoords$suggestLookPos(
			CommandContext<S> context,
			SuggestionsBuilder builder,
			CallbackInfoReturnable<CompletableFuture<Suggestions>> cir) {
		if (!(context.getSource() instanceof SharedSuggestionProvider provider)) {
			return;
		}
		String remaining = builder.getRemaining();
		if (!remaining.isEmpty() && remaining.charAt(0) == '^') {
			return;
		}
		cir.setReturnValue(LookCoordinates.suggestCoordinates(
				remaining, provider.getRelevantCoordinates(), builder, this::parse));
	}
}

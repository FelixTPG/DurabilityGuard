package dev.xilef.durabilityguard.mixin;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import dev.xilef.durabilityguard.ToolGuard;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientPacketListener;
import net.minecraft.client.multiplayer.MultiPlayerGameMode;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.network.protocol.Packet;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.component.PiercingWeapon;
import net.minecraft.world.item.component.SwingAnimation;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.EntityHitResult;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** Durability is charged by the server, so an action has to be stopped before its packet is sent. */
@Mixin(MultiPlayerGameMode.class)
public abstract class MultiPlayerGameModeMixin {
    @Shadow
    @Final
    private Minecraft minecraft;

    @Shadow
    private boolean isDestroying;

    @Unique
    private boolean durabilityguard$blockedUse;

    @Shadow
    public abstract void stopDestroyBlock();

    @Inject(method = "startDestroyBlock", at = @At("HEAD"), cancellable = true)
    private void durabilityguard$guardStartDestroy(BlockPos pos, Direction direction, CallbackInfoReturnable<Boolean> cir) {
        if (ToolGuard.blocksMining(this.minecraft, pos)) {
            cir.setReturnValue(false);
        }
    }

    @Inject(method = "continueDestroyBlock", at = @At("HEAD"), cancellable = true)
    private void durabilityguard$guardContinueDestroy(BlockPos pos, Direction direction, CallbackInfoReturnable<Boolean> cir) {
        if (ToolGuard.blocksMining(this.minecraft, pos)) {
            // Without this, switching to the worn-out tool while mining leaves the crack overlay behind.
            if (this.isDestroying) {
                this.stopDestroyBlock();
            }
            cir.setReturnValue(false);
        }
    }

    @Inject(method = "attack", at = @At("HEAD"), cancellable = true)
    private void durabilityguard$guardAttack(Player player, Entity target, CallbackInfo ci) {
        if (ToolGuard.blocksAttack(this.minecraft, player)) {
            ci.cancel();
        }
    }

    @Inject(method = "piercingAttack", at = @At("HEAD"), cancellable = true)
    private void durabilityguard$guardPiercingAttack(SwingAnimation swingAnimation, PiercingWeapon weapon, CallbackInfo ci) {
        if (ToolGuard.blocksPiercingAttack(this.minecraft)) {
            ci.cancel();
        }
    }

    @Inject(method = "interact", at = @At("HEAD"), cancellable = true)
    private void durabilityguard$guardInteract(Player player, Entity entity, EntityHitResult hitResult, InteractionHand hand,
                                               CallbackInfoReturnable<InteractionResult> cir) {
        if (ToolGuard.blocksInteract(this.minecraft, player, entity, hand)) {
            cir.setReturnValue(InteractionResult.FAIL);
        }
    }

    @Inject(method = "useItem", at = @At("HEAD"), cancellable = true)
    private void durabilityguard$guardUseItem(Player player, InteractionHand hand, CallbackInfoReturnable<InteractionResult> cir) {
        if (ToolGuard.blocksUse(this.minecraft, player, hand)) {
            cir.setReturnValue(InteractionResult.FAIL);
        }
    }

    @WrapOperation(
            method = "performUseItemOn",
            at = @At(value = "INVOKE",
                    target = "Lnet/minecraft/world/level/block/state/BlockState;useItemOn(Lnet/minecraft/world/item/ItemStack;Lnet/minecraft/world/level/Level;Lnet/minecraft/world/entity/player/Player;Lnet/minecraft/world/InteractionHand;Lnet/minecraft/world/phys/BlockHitResult;)Lnet/minecraft/world/InteractionResult;"))
    private InteractionResult durabilityguard$guardUseByBlock(BlockState state, ItemStack stack, Level level, Player player,
                                                              InteractionHand hand, BlockHitResult hitResult,
                                                              Operation<InteractionResult> original) {
        if (ToolGuard.blocksUseByBlock(this.minecraft, stack, state)) {
            this.durabilityguard$blockedUse = true;
            // Vanilla continues with ItemStack#useOn after this, where the click is ended.
            return InteractionResult.PASS;
        }
        return original.call(state, stack, level, player, hand, hitResult);
    }

    /** Not cancelled as a whole, so chests and buttons keep working with a worn-out tool in hand. */
    @WrapOperation(
            method = "performUseItemOn",
            at = @At(value = "INVOKE",
                    target = "Lnet/minecraft/world/item/ItemStack;useOn(Lnet/minecraft/world/item/context/UseOnContext;)Lnet/minecraft/world/InteractionResult;"))
    private InteractionResult durabilityguard$guardUseOn(ItemStack stack, UseOnContext context, Operation<InteractionResult> original) {
        if (this.durabilityguard$blockedUse || ToolGuard.blocksUseOn(this.minecraft, context)) {
            this.durabilityguard$blockedUse = true;
            return InteractionResult.FAIL;
        }
        return original.call(stack, context);
    }

    /** Vanilla sends the packet no matter how the prediction went, and the server would still use the tool. */
    @WrapOperation(
            method = "startPrediction",
            at = @At(value = "INVOKE",
                    target = "Lnet/minecraft/client/multiplayer/ClientPacketListener;send(Lnet/minecraft/network/protocol/Packet;)V"))
    private void durabilityguard$dropBlockedPrediction(ClientPacketListener connection, Packet<?> packet, Operation<Void> original) {
        if (this.durabilityguard$blockedUse) {
            this.durabilityguard$blockedUse = false;
            return;
        }
        original.call(connection, packet);
    }
}

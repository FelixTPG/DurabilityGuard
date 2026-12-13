package dev.xilef.durabilityguard;

import net.minecraft.ChatFormatting;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.multiplayer.MultiPlayerGameMode;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Holder;
import net.minecraft.core.component.BlockTransformer;
import net.minecraft.core.component.DataComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.tags.BlockTags;
import net.minecraft.tags.ItemTags;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.animal.armadillo.Armadillo;
import net.minecraft.world.entity.animal.golem.CopperGolem;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.BrushItem;
import net.minecraft.world.item.CrossbowItem;
import net.minecraft.world.item.FishingRodItem;
import net.minecraft.world.item.FlintAndSteelItem;
import net.minecraft.world.item.FoodOnAStickItem;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.ShearsItem;
import net.minecraft.world.item.component.Tool;
import net.minecraft.world.item.component.Weapon;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.item.equipment.Equippable;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.BeehiveBlock;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.CampfireBlock;
import net.minecraft.world.level.block.GrowingPlantHeadBlock;
import net.minecraft.world.level.block.PumpkinBlock;
import net.minecraft.world.level.block.TntBlock;
import net.minecraft.world.level.block.WeatheringCopper;
import net.minecraft.world.level.block.WeatheringCopperGolemStatueBlock;
import net.minecraft.world.level.block.state.BlockState;

/**
 * The client only learns what an action costs once the server has charged it, so the costs and
 * conditions of 26.3 are repeated here and have to be checked again on every Minecraft update.
 */
public final class ToolGuard {
    /** Reeling in a hooked entity. */
    private static final int FISHING_ROD_WORST_CASE = 5;
    /** Multishot. */
    private static final int CROSSBOW_WORST_CASE = 3;
    /** Carrot on a stick boost; the warped fungus variant only costs 1. */
    private static final int FOOD_ON_A_STICK_WORST_CASE = 7;
    private static final int ARMADILLO_BRUSH_COST = 16;

    private static final ClassValue<Boolean> OVERRIDES_USE_ON = overridesItemMethod("useOn", UseOnContext.class);
    private static final ClassValue<Boolean> OVERRIDES_USE =
            overridesItemMethod("use", Level.class, Player.class, InteractionHand.class);

    /** Not persisted on purpose, so a forgotten toggle does not cost a tool in the next session. */
    private static boolean active = true;

    private ToolGuard() {
    }

    public static boolean isActive() {
        return active && GuardConfig.get().protectionEnabled;
    }

    static void toggle(Minecraft minecraft) {
        active = !active;
        Component message = active
                ? Component.translatable("message.durabilityguard.enabled").withStyle(ChatFormatting.GREEN)
                : Component.translatable("message.durabilityguard.disabled").withStyle(ChatFormatting.GOLD);
        minecraft.gui.hud.setOverlayMessage(message, false);
    }

    public static boolean isGuardedItem(ItemStack stack) {
        if (stack.isEmpty() || !stack.isDamageableItem()) {
            return false;
        }
        GuardConfig config = GuardConfig.get();
        if (stack.getMaxDamage() <= config.exemptMaxDurability) {
            return false;
        }
        // Armor loses durability by being worn, which cannot be blocked. Shields are equippable too, but in the hand.
        Equippable equippable = stack.get(DataComponents.EQUIPPABLE);
        if (equippable != null && equippable.slot().getType() != EquipmentSlot.Type.HAND) {
            return false;
        }
        return !config.exemptAdventureItems
                || !(stack.has(DataComponents.CAN_BREAK) || stack.has(DataComponents.CAN_PLACE_ON));
    }

    public static boolean isPlayerExempt(Minecraft minecraft) {
        MultiPlayerGameMode gameMode = minecraft.gameMode;
        if (gameMode == null) {
            return true;
        }
        GameType mode = gameMode.getPlayerMode();
        if (mode == GameType.CREATIVE || mode == GameType.SPECTATOR) {
            return true;
        }
        return mode == GameType.ADVENTURE && GuardConfig.get().exemptAdventureMode;
    }

    public static int remaining(ItemStack stack) {
        return stack.getMaxDamage() - stack.getDamageValue();
    }

    public static boolean blocksMining(Minecraft minecraft, BlockPos pos) {
        LocalPlayer player = minecraft.player;
        ClientLevel level = minecraft.level;
        if (player == null || level == null) {
            return false;
        }
        ItemStack stack = player.getMainHandItem();
        Tool tool = stack.get(DataComponents.TOOL);
        if (tool == null) {
            return false;
        }
        BlockState state = level.getBlockState(pos);
        // Shears are the only tool that also wears down on blocks without hardness, such as grass.
        boolean free = stack.getItem() instanceof ShearsItem
                ? state.is(BlockTags.FIRE)
                : state.getDestroySpeed(level, pos) == 0.0F;
        return !free && guard(minecraft, stack, tool.damagePerBlock());
    }

    public static boolean blocksAttack(Minecraft minecraft, Player player) {
        ItemStack stack = player.getMainHandItem();
        Weapon weapon = stack.get(DataComponents.WEAPON);
        return weapon != null && guard(minecraft, stack, weapon.itemDamagePerAttack());
    }

    public static boolean blocksPiercingAttack(Minecraft minecraft) {
        LocalPlayer player = minecraft.player;
        if (player == null) {
            return false;
        }
        ItemStack stack = player.getMainHandItem();
        Weapon weapon = stack.get(DataComponents.WEAPON);
        return guard(minecraft, stack, weapon != null ? Math.max(1, weapon.itemDamagePerAttack()) : 1);
    }

    /** Some blocks handle the tool themselves and charge for it before {@link ItemStack#useOn} is reached. */
    public static boolean blocksUseByBlock(Minecraft minecraft, ItemStack stack, BlockState state) {
        Block block = state.getBlock();
        boolean wearsTool = switch (block) {
            case BeehiveBlock _ -> stack.is(Items.SHEARS)
                    && state.getValue(BeehiveBlock.HONEY_LEVEL) >= BeehiveBlock.MAX_HONEY_LEVELS;
            case PumpkinBlock _ -> stack.is(Items.SHEARS);
            case TntBlock _ -> stack.is(Items.FLINT_AND_STEEL);
            case CampfireBlock _ -> stack.is(ItemTags.DOUSES_CAMPFIRES) && state.getValue(CampfireBlock.LIT);
            case WeatheringCopperGolemStatueBlock statue -> stack.is(ItemTags.AXES)
                    && statue.getAge() != WeatheringCopper.WeatherState.UNAFFECTED;
            default -> false;
        };
        return wearsTool && guard(minecraft, stack, 1);
    }

    public static boolean blocksUseOn(Minecraft minecraft, UseOnContext context) {
        return guard(minecraft, context.getItemInHand(), useOnCost(context));
    }

    /**
     * A blocked click also skips the offhand. Clicks that would not wear the tool have to cost 0 here,
     * otherwise a worn-out axe would keep the player from placing torches with the other hand.
     */
    private static int useOnCost(UseOnContext context) {
        ItemStack stack = context.getItemInHand();
        Level level = context.getLevel();
        BlockPos pos = context.getClickedPos();
        if (stack.getItem() instanceof ShearsItem) {
            BlockState state = level.getBlockState(pos);
            if (state.getBlock() instanceof GrowingPlantHeadBlock plant && !plant.isMaxAge(state)) {
                return 1;
            }
        } else if (OVERRIDES_USE_ON.get(stack.getItem().getClass())) {
            return 1;
        }
        Holder<BlockTransformer> transformer = stack.get(DataComponents.BLOCK_TRANSFORMER);
        if (transformer == null || shieldTakesPrecedence(context)) {
            return 0;
        }
        for (BlockTransformer.BlockTransformData transform : transformer.value().transforms()) {
            if (!transform.disallowedFaces().contains(context.getClickedFace())
                    && transform.blockStateProvider().value().getOptionalState(level, level.getRandom(), pos) != null) {
                return transform.itemDamagePerUse();
            }
        }
        return 0;
    }

    /** Vanilla raises an offhand shield instead of stripping or tilling unless the player sneaks. */
    private static boolean shieldTakesPrecedence(UseOnContext context) {
        Player player = context.getPlayer();
        return player != null
                && context.getHand() == InteractionHand.MAIN_HAND
                && player.getOffhandItem().has(DataComponents.BLOCKS_ATTACKS)
                && !player.isSecondaryUseActive();
    }

    public static boolean blocksUse(Minecraft minecraft, Player player, InteractionHand hand) {
        ItemStack stack = player.getItemInHand(hand);
        Item item = stack.getItem();
        if (!OVERRIDES_USE.get(item.getClass())
                && !stack.has(DataComponents.BLOCKS_ATTACKS)
                && !stack.has(DataComponents.KINETIC_WEAPON)
                && !stack.has(DataComponents.CONSUMABLE)) {
            return false;
        }
        int cost = 1;
        if (item instanceof FishingRodItem) {
            if (player.fishing != null) {
                // Blocking this would leave the hook in the water with no way to reel it in.
                return false;
            }
            cost = FISHING_ROD_WORST_CASE;
        } else if (item instanceof CrossbowItem) {
            cost = CROSSBOW_WORST_CASE;
        } else if (item instanceof FoodOnAStickItem) {
            cost = FOOD_ON_A_STICK_WORST_CASE;
        }
        return guard(minecraft, stack, cost);
    }

    public static boolean blocksInteract(Minecraft minecraft, Player player, Entity target, InteractionHand hand) {
        ItemStack stack = player.getItemInHand(hand);
        Item item = stack.getItem();
        int cost;
        if (item instanceof ShearsItem || item instanceof FlintAndSteelItem
                || target instanceof CopperGolem && stack.is(ItemTags.AXES)) {
            cost = 1;
        } else if (item instanceof BrushItem && target instanceof Armadillo) {
            cost = ARMADILLO_BRUSH_COST;
        } else {
            return false;
        }
        return guard(minecraft, stack, cost);
    }

    private static boolean guard(Minecraft minecraft, ItemStack stack, int cost) {
        if (cost <= 0 || !isActive() || !isGuardedItem(stack) || isPlayerExempt(minecraft)) {
            return false;
        }
        if (remaining(stack) - cost >= GuardConfig.get().minimumDurability) {
            return false;
        }
        if (GuardConfig.get().showActionBar) {
            minecraft.gui.hud.setOverlayMessage(
                    Component.translatable("message.durabilityguard.blocked",
                                    stack.getHoverName(), remaining(stack), stack.getMaxDamage())
                            .withStyle(ChatFormatting.RED),
                    false);
        }
        return true;
    }

    private static ClassValue<Boolean> overridesItemMethod(String name, Class<?>... parameterTypes) {
        return new ClassValue<>() {
            @Override
            protected Boolean computeValue(Class<?> type) {
                try {
                    return type.getMethod(name, parameterTypes).getDeclaringClass() != Item.class;
                } catch (NoSuchMethodException e) {
                    return false;
                }
            }
        };
    }
}

package dev.xilef.durabilityguard;

import net.minecraft.core.Direction;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.animal.cow.Cow;
import net.minecraft.world.entity.animal.golem.CopperGolem;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.BeehiveBlock;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.CampfireBlock;
import net.minecraft.world.level.block.GrowingPlantHeadBlock;
import net.minecraft.world.level.block.WeatheringCopper;
import net.minecraft.world.level.block.WeatheringCopperGolemStatueBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.EntityHitResult;
import net.minecraft.world.phys.Vec3;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertTrue;

class ToolGuardTest {
    private FakeClient client;

    @BeforeAll
    static void bootstrap() {
        FakeClient.bootstrap();
    }

    @BeforeEach
    void createClient() {
        client = new FakeClient();
    }

    @Test
    void toolsWithEnoughDurabilityAreNotBlocked() {
        assertClickAllowed(worn(Items.IRON_AXE, 2), Blocks.OAK_LOG.defaultBlockState());
        assertClickAllowed(worn(Items.SHEARS, 2), Blocks.PUMPKIN.defaultBlockState());
        assertUseAllowed(worn(Items.SHIELD, 2));
        assertMiningAllowed(worn(Items.IRON_PICKAXE, 2), Blocks.STONE.defaultBlockState());
    }

    @Test
    void blocksThatWearTheToolThemselvesAreGuarded() {
        BlockState fullHive = Blocks.BEEHIVE.defaultBlockState()
                .setValue(BeehiveBlock.HONEY_LEVEL, BeehiveBlock.MAX_HONEY_LEVELS);
        assertClickBlocked(worn(Items.SHEARS, 1), fullHive);
        assertClickBlocked(worn(Items.SHEARS, 1), Blocks.PUMPKIN.defaultBlockState());
        assertClickBlocked(worn(Items.FLINT_AND_STEEL, 1), Blocks.TNT.defaultBlockState());
        assertClickBlocked(worn(Items.IRON_SHOVEL, 1),
                Blocks.CAMPFIRE.defaultBlockState().setValue(CampfireBlock.LIT, true));
        assertClickBlocked(worn(Items.IRON_AXE, 1), oxidizedGolemStatue());
    }

    @Test
    void itemActionsOnBlocksAreGuarded() {
        assertClickBlocked(worn(Items.IRON_AXE, 1), Blocks.OAK_LOG.defaultBlockState());
        assertClickBlocked(worn(Items.IRON_SHOVEL, 1), Blocks.GRASS_BLOCK.defaultBlockState());
        assertClickBlocked(worn(Items.IRON_HOE, 1), Blocks.DIRT.defaultBlockState());
        assertClickBlocked(worn(Items.FLINT_AND_STEEL, 1), Blocks.STONE.defaultBlockState());
        assertClickBlocked(worn(Items.BRUSH, 1), Blocks.SAND.defaultBlockState());
        assertClickBlocked(worn(Items.SHEARS, 1),
                Blocks.CAVE_VINES.defaultBlockState().setValue(GrowingPlantHeadBlock.AGE, 0));
    }

    @Test
    void clicksThatDoNotWearTheToolLeaveTheOffhandUsable() {
        client.player.offhand = new ItemStack(Items.TORCH);
        assertClickAllowed(worn(Items.IRON_AXE, 1), Blocks.STONE.defaultBlockState());
        assertClickAllowed(worn(Items.IRON_HOE, 1), Blocks.STONE.defaultBlockState());
        assertClickAllowed(worn(Items.SHEARS, 1), Blocks.STONE.defaultBlockState());
        assertClickAllowed(worn(Items.SHEARS, 1), Blocks.BEEHIVE.defaultBlockState());
        assertClickAllowed(worn(Items.IRON_SHOVEL, 1), Blocks.GRASS_BLOCK.defaultBlockState(), Direction.DOWN);
    }

    @Test
    void offhandShieldTakesPrecedenceUnlessSneaking() {
        client.player.offhand = new ItemStack(Items.SHIELD);
        assertClickAllowed(worn(Items.IRON_AXE, 1), Blocks.OAK_LOG.defaultBlockState());
        client.player.sneaking = true;
        assertClickBlocked(worn(Items.IRON_AXE, 1), Blocks.OAK_LOG.defaultBlockState());
    }

    @Test
    void adventureMapToolsAreIgnored() {
        ItemStack singleUse = new ItemStack(Items.IRON_AXE);
        singleUse.set(DataComponents.MAX_DAMAGE, 1);
        assertClickAllowed(singleUse, Blocks.OAK_LOG.defaultBlockState());
    }

    @Test
    void usingItemsIsGuarded() {
        assertUseBlocked(worn(Items.SHIELD, 1));
        assertUseBlocked(worn(Items.BOW, 1));
        assertUseBlocked(worn(Items.FISHING_ROD, 5));
    }

    @Test
    void wornArmorIsIgnored() {
        assertFalse(ToolGuard.isGuardedItem(worn(Items.IRON_CHESTPLATE, 1)));
        assertFalse(ToolGuard.isGuardedItem(worn(Items.ELYTRA, 1)));
    }

    @Test
    void miningIsGuarded() {
        assertMiningBlocked(worn(Items.IRON_PICKAXE, 1), Blocks.STONE.defaultBlockState());
        assertMiningAllowed(worn(Items.IRON_PICKAXE, 1), Blocks.TORCH.defaultBlockState());
        assertMiningBlocked(worn(Items.SHEARS, 1), Blocks.SHORT_GRASS.defaultBlockState());
        assertMiningAllowed(worn(Items.SHEARS, 1), Blocks.FIRE.defaultBlockState());
    }

    @Test
    void entityInteractionsAreGuarded() {
        Entity golem = FakeClient.allocate(CopperGolem.class);
        Entity cow = FakeClient.allocate(Cow.class);
        assertInteractionBlocked(worn(Items.IRON_AXE, 1), golem);
        assertInteractionBlocked(worn(Items.SHEARS, 1), cow);

        client.player.mainHand = worn(Items.IRON_AXE, 1);
        assertFalse(ToolGuard.blocksInteract(client.minecraft, client.player, cow, InteractionHand.MAIN_HAND));
    }

    private static ItemStack worn(Item item, int remaining) {
        ItemStack stack = new ItemStack(item);
        stack.setDamageValue(stack.getMaxDamage() - remaining);
        return stack;
    }

    private static BlockState oxidizedGolemStatue() {
        for (Block block : BuiltInRegistries.BLOCK) {
            if (block instanceof WeatheringCopperGolemStatueBlock statue
                    && statue.getAge() == WeatheringCopper.WeatherState.OXIDIZED) {
                return statue.defaultBlockState();
            }
        }
        throw new AssertionError("no oxidized copper golem statue");
    }

    private InteractionResult click(ItemStack tool, BlockState state, Direction face) {
        client.player.mainHand = tool;
        if (client.player.offhand == null) {
            client.player.offhand = ItemStack.EMPTY;
        }
        client.level.target = state;
        client.connection.sentPackets = 0;
        BlockHitResult hit = new BlockHitResult(Vec3.atCenterOf(FakeClient.TARGET), face, FakeClient.TARGET, false);
        return client.gameMode.useItemOn(client.player, InteractionHand.MAIN_HAND, hit);
    }

    private void assertClickBlocked(ItemStack tool, BlockState state) {
        InteractionResult result = click(tool, state, Direction.UP);
        assertEquals(0, client.connection.sentPackets, () -> tool + " on " + state + " reached the server");
        assertInstanceOf(InteractionResult.Fail.class, result);
    }

    private void assertClickAllowed(ItemStack tool, BlockState state) {
        assertClickAllowed(tool, state, Direction.UP);
    }

    /** Vanilla skips the offhand after a Fail, so sending the packet alone is not enough. */
    private void assertClickAllowed(ItemStack tool, BlockState state, Direction face) {
        InteractionResult result = click(tool, state, face);
        assertEquals(1, client.connection.sentPackets, () -> tool + " on " + state + " was blocked");
        assertFalse(result instanceof InteractionResult.Fail, () -> tool + " on " + state + " ended the click");
    }

    private InteractionResult use(ItemStack stack) {
        client.player.mainHand = stack;
        client.player.offhand = ItemStack.EMPTY;
        client.connection.sentPackets = 0;
        return client.gameMode.useItem(client.player, InteractionHand.MAIN_HAND);
    }

    private void assertUseBlocked(ItemStack stack) {
        assertInstanceOf(InteractionResult.Fail.class, use(stack));
        assertEquals(0, client.connection.sentPackets, () -> stack + " reached the server");
    }

    private void assertUseAllowed(ItemStack stack) {
        use(stack);
        assertEquals(1, client.connection.sentPackets, () -> stack + " was blocked");
    }

    private void assertMiningBlocked(ItemStack tool, BlockState state) {
        client.player.mainHand = tool;
        client.level.target = state;
        client.connection.sentPackets = 0;
        assertTrue(ToolGuard.blocksMining(client.minecraft, FakeClient.TARGET), () -> tool + " can mine " + state);
        assertFalse(client.gameMode.startDestroyBlock(FakeClient.TARGET, Direction.UP));
        assertEquals(0, client.connection.sentPackets);
    }

    private void assertMiningAllowed(ItemStack tool, BlockState state) {
        client.player.mainHand = tool;
        client.level.target = state;
        assertFalse(ToolGuard.blocksMining(client.minecraft, FakeClient.TARGET), () -> tool + " cannot mine " + state);
    }

    private void assertInteractionBlocked(ItemStack tool, Entity target) {
        client.player.mainHand = tool;
        client.connection.sentPackets = 0;
        InteractionResult result = client.gameMode.interact(client.player, target,
                new EntityHitResult(target, Vec3.ZERO), InteractionHand.MAIN_HAND);
        assertInstanceOf(InteractionResult.Fail.class, result);
        assertEquals(0, client.connection.sentPackets);
    }
}

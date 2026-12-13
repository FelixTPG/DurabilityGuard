package dev.xilef.durabilityguard;

import net.minecraft.SharedConstants;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Gui;
import net.minecraft.client.gui.Hud;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.multiplayer.ClientPacketListener;
import net.minecraft.client.multiplayer.MultiPlayerGameMode;
import net.minecraft.client.multiplayer.PlayerInfo;
import net.minecraft.client.multiplayer.prediction.BlockStatePredictionHandler;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.Holder;
import net.minecraft.core.Registry;
import net.minecraft.core.WritableRegistry;
import net.minecraft.core.component.DataComponentInitializers;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.data.registries.VanillaRegistries;
import net.minecraft.network.protocol.Packet;
import net.minecraft.server.Bootstrap;
import net.minecraft.server.packs.PackType;
import net.minecraft.server.packs.repository.ServerPacksSource;
import net.minecraft.server.packs.resources.MultiPackResourceManager;
import net.minecraft.server.packs.resources.ResourceManager;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundSource;
import net.minecraft.tags.TagLoader;
import net.minecraft.util.RandomSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Abilities;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.flag.FeatureFlagSet;
import net.minecraft.world.flag.FeatureFlags;
import net.minecraft.world.item.ItemCooldowns;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.border.WorldBorder;
import net.minecraft.world.level.gameevent.GameEvent;
import net.minecraft.world.phys.Vec3;
import org.objenesis.ObjenesisStd;

import java.lang.reflect.Field;
import java.util.List;

/**
 * A real client needs a window and a server connection. This skips the constructors that ask for them, so
 * the tests can send clicks through the real {@link MultiPlayerGameMode} with the mixins applied.
 */
final class FakeClient {
    static final BlockPos TARGET = new BlockPos(0, 64, 0);
    private static final ObjenesisStd OBJENESIS = new ObjenesisStd();
    private static boolean bootstrapped;

    final Minecraft minecraft = allocate(Minecraft.class);
    final Connection connection = allocate(Connection.class);
    final World level = allocate(World.class);
    final TestPlayer player = allocate(TestPlayer.class);
    final MultiPlayerGameMode gameMode = new MultiPlayerGameMode(minecraft, connection);

    FakeClient() {
        level.border = new WorldBorder();
        level.randomSource = RandomSource.create();
        setField(Level.class, level, "soundSeedGenerator", RandomSource.create());
        setField(ClientLevel.class, level, "blockStatePredictionHandler", new BlockStatePredictionHandler());

        player.world = level;
        player.itemCooldowns = new ItemCooldowns();
        player.playerInventory = allocate(Inventory.class);
        player.playerAbilities = new Abilities();
        setField(LocalPlayer.class, player, "connection", connection);

        Gui gui = allocate(Gui.class);
        setField(Gui.class, gui, "hud", allocate(Hud.class));
        setField(Minecraft.class, minecraft, "gui", gui);
        setField(MultiPlayerGameMode.class, gameMode, "localPlayerMode", GameType.SURVIVAL);
        minecraft.gameMode = gameMode;
        minecraft.level = level;
        minecraft.player = player;
    }

    /** The guard depends on item components and tags, which vanilla only fills in while loading a world. */
    static void bootstrap() {
        if (bootstrapped) {
            return;
        }
        bootstrapped = true;
        SharedConstants.tryDetectVersion();
        Bootstrap.bootStrap();
        ResourceManager resources = new MultiPackResourceManager(PackType.SERVER_DATA,
                List.of(ServerPacksSource.createVanillaPackSource().fullResources()));
        BuiltInRegistries.REGISTRY.forEach(registry -> loadTags(resources, registry));
        BuiltInRegistries.DATA_COMPONENT_INITIALIZERS.build(VanillaRegistries.createWorldLookup())
                .forEach(DataComponentInitializers.PendingComponents::apply);
        BuiltInRegistries.REGISTRY.forEach(Registry::freeze);
    }

    static <T> T allocate(Class<T> type) {
        return OBJENESIS.newInstance(type);
    }

    private static <T> void loadTags(ResourceManager resources, Registry<T> registry) {
        TagLoader.loadTagsForRegistry(resources, (WritableRegistry<T>) registry);
    }

    private static void setField(Class<?> owner, Object target, String name, Object value) {
        try {
            Field field = owner.getDeclaredField(name);
            field.setAccessible(true);
            field.set(target, value);
        } catch (ReflectiveOperationException e) {
            throw new AssertionError(e);
        }
    }

    static final class Connection extends ClientPacketListener {
        int sentPackets;

        private Connection() {
            super(null, null, null);
        }

        @Override
        public void send(Packet<?> packet) {
            sentPackets++;
        }

        @Override
        public boolean isFeatureEnabled(FeatureFlagSet features) {
            return true;
        }
    }

    static final class World extends ClientLevel {
        BlockState target;
        private WorldBorder border;
        private RandomSource randomSource;

        private World() {
            super(null, null, null, null, 0, 0, null, false, 0L, 0);
        }

        @Override
        public BlockState getBlockState(BlockPos pos) {
            return pos.equals(TARGET) ? target : Blocks.AIR.defaultBlockState();
        }

        @Override
        public BlockEntity getBlockEntity(BlockPos pos) {
            return null;
        }

        @Override
        public boolean setBlock(BlockPos pos, BlockState state, int flags, int recursionLeft) {
            return true;
        }

        @Override
        public RandomSource getRandom() {
            return randomSource;
        }

        @Override
        public WorldBorder getWorldBorder() {
            return border;
        }

        @Override
        public boolean isClientSide() {
            return true;
        }

        @Override
        public FeatureFlagSet enabledFeatures() {
            return FeatureFlags.DEFAULT_FLAGS;
        }

        @Override
        public void playSeededSound(Entity except, double x, double y, double z, Holder<SoundEvent> sound,
                                    SoundSource source, float volume, float pitch, long seed) {
        }

        @Override
        public void levelEvent(Entity source, int type, BlockPos pos, int data) {
        }

        @Override
        public void gameEvent(Holder<GameEvent> event, Vec3 position, GameEvent.Context context) {
        }
    }

    static final class TestPlayer extends LocalPlayer {
        ItemStack mainHand;
        ItemStack offhand;
        boolean sneaking;
        private Level world;
        private ItemCooldowns itemCooldowns;
        private Inventory playerInventory;
        private Abilities playerAbilities;

        private TestPlayer() {
            super(null, null, null, null, null, null, false, null, null);
        }

        @Override
        public ItemStack getMainHandItem() {
            return mainHand;
        }

        @Override
        public ItemStack getOffhandItem() {
            return offhand;
        }

        @Override
        public ItemStack getItemInHand(InteractionHand hand) {
            return hand == InteractionHand.MAIN_HAND ? mainHand : offhand;
        }

        @Override
        public void setItemInHand(InteractionHand hand, ItemStack stack) {
        }

        @Override
        public void startUsingItem(InteractionHand hand) {
        }

        @Override
        public boolean isSecondaryUseActive() {
            return sneaking;
        }

        @Override
        public boolean hasInfiniteMaterials() {
            return false;
        }

        @Override
        public ItemCooldowns getCooldowns() {
            return itemCooldowns;
        }

        @Override
        public Inventory getInventory() {
            return playerInventory;
        }

        @Override
        public Abilities getAbilities() {
            return playerAbilities;
        }

        @Override
        public Level level() {
            return world;
        }

        @Override
        public Direction getDirection() {
            return Direction.NORTH;
        }

        @Override
        protected PlayerInfo getPlayerInfo() {
            return null;
        }
    }
}

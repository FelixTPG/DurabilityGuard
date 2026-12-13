package dev.xilef.durabilityguard;

import com.mojang.blaze3d.platform.InputConstants;
import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.keymapping.v1.KeyMappingHelper;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.resources.Identifier;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

public final class DurabilityGuard implements ClientModInitializer {
    public static final String MOD_ID = "durabilityguard";
    public static final Logger LOGGER = LoggerFactory.getLogger("Durability Guard");

    private static KeyMapping toggleKey;

    @Override
    public void onInitializeClient() {
        GuardConfig.load();

        KeyMapping.Category category = KeyMapping.Category.register(Identifier.fromNamespaceAndPath(MOD_ID, "main"));
        // Unbound by default so it cannot clash with the keys of other mods.
        toggleKey = KeyMappingHelper.registerKeyMapping(
                new KeyMapping("key.durabilityguard.toggle", InputConstants.UNKNOWN.getValue(), category));

        ClientTickEvents.END_CLIENT_TICK.register(DurabilityGuard::onClientTick);
    }

    private static void onClientTick(Minecraft minecraft) {
        while (toggleKey.consumeClick()) {
            ToolGuard.toggle(minecraft);
        }
        WarningVignette.tick(minecraft);
    }
}

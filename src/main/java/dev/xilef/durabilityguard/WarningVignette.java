package dev.xilef.durabilityguard;

import net.minecraft.client.DeltaTracker;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.client.renderer.RenderPipelines;
import net.minecraft.resources.Identifier;
import net.minecraft.util.ARGB;
import net.minecraft.util.Mth;
import net.minecraft.world.item.ItemStack;

public final class WarningVignette {
    private static final Identifier VIGNETTE_LOCATION = Identifier.withDefaultNamespace("textures/misc/vignette.png");
    /** Starting at 0 would make the first uses below the threshold go unnoticed. */
    private static final float MIN_STRENGTH = 0.35F;

    private static float previousStrength;
    private static float strength;
    private static boolean critical;

    private WarningVignette() {
    }

    static void tick(Minecraft minecraft) {
        previousStrength = strength;
        float target = targetStrength(minecraft);
        strength += (target - strength) * (target > strength ? 0.5F : 0.25F);
        if (Math.abs(target - strength) < 0.001F) {
            strength = target;
        }
    }

    private static float targetStrength(Minecraft minecraft) {
        critical = false;
        LocalPlayer player = minecraft.player;
        if (!GuardConfig.get().warningEnabled || player == null || ToolGuard.isPlayerExempt(minecraft)) {
            return 0.0F;
        }
        return Math.max(severity(player.getMainHandItem()), severity(player.getOffhandItem()));
    }

    private static float severity(ItemStack stack) {
        if (!ToolGuard.isGuardedItem(stack)) {
            return 0.0F;
        }
        GuardConfig config = GuardConfig.get();
        int remaining = ToolGuard.remaining(stack);
        int threshold = config.warningThreshold(stack.getMaxDamage());
        if (remaining > threshold) {
            return 0.0F;
        }
        int floor = config.minimumDurability;
        if (remaining <= floor) {
            critical = true;
            return 1.0F;
        }
        float closeness = 1.0F - (float) (remaining - floor) / Math.max(1, threshold - floor);
        return MIN_STRENGTH + (1.0F - MIN_STRENGTH) * closeness;
    }

    public static void extract(GuiGraphicsExtractor graphics, DeltaTracker deltaTracker) {
        float value = Mth.lerp(deltaTracker.getGameTimeDeltaPartialTick(false), previousStrength, strength);
        if (value <= 0.001F) {
            return;
        }
        if (critical) {
            double seconds = (System.currentTimeMillis() % 60_000L) / 1000.0;
            value *= 0.8F + 0.2F * (float) (0.5 + 0.5 * Math.sin(seconds * Math.PI * 2.0));
        }
        value = Mth.clamp(value * (float) GuardConfig.get().warningStrength, 0.0F, 1.0F);

        // The vignette pipeline darkens each channel by this color, so taking out green and blue leaves red.
        int color = ARGB.colorFromFloat(1.0F, 0.0F, value, value);
        int width = graphics.guiWidth();
        int height = graphics.guiHeight();
        graphics.blit(RenderPipelines.VIGNETTE, VIGNETTE_LOCATION, 0, 0, 0.0F, 0.0F, width, height, width, height, color);
    }
}

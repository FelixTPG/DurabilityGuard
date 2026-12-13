package dev.xilef.durabilityguard;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.JsonParseException;
import net.fabricmc.loader.api.FabricLoader;

import java.io.IOException;
import java.io.Reader;
import java.io.Writer;
import java.nio.file.Files;
import java.nio.file.Path;

public final class GuardConfig {
    private static final Gson GSON = new GsonBuilder().setPrettyPrinting().create();
    private static final String FILE_NAME = "durability-guard.json";

    private static GuardConfig instance = new GuardConfig();

    public boolean protectionEnabled = true;
    public int minimumDurability = 1;

    public boolean warningEnabled = true;
    public int warnAtDurability = 50;
    public double warnAtPercent = 4.0;
    /** The percentage alone would warn about a wooden pickaxe only for its last 3 uses. */
    public int warnAtLeast = 5;
    public double warningStrength = 1.0;

    /** Adventure maps hand out tools with 1/1 durability that are meant to break after a single use. */
    public int exemptMaxDurability = 1;
    public boolean exemptAdventureItems = true;
    public boolean exemptAdventureMode = true;

    public boolean showActionBar = true;

    public static GuardConfig get() {
        return instance;
    }

    public int warningThreshold(int maxDurability) {
        int byPercent = (int) Math.ceil(maxDurability * warnAtPercent / 100.0);
        return Math.min(warnAtDurability, Math.max(warnAtLeast, byPercent));
    }

    static void load() {
        Path path = FabricLoader.getInstance().getConfigDir().resolve(FILE_NAME);
        if (Files.exists(path)) {
            try (Reader reader = Files.newBufferedReader(path)) {
                GuardConfig loaded = GSON.fromJson(reader, GuardConfig.class);
                if (loaded != null) {
                    instance = loaded;
                }
            } catch (IOException | JsonParseException e) {
                // Return without writing, so a typo does not cost the user the rest of their settings.
                DurabilityGuard.LOGGER.error("Could not read {}, using defaults", path, e);
                instance.sanitize();
                return;
            }
        }
        instance.sanitize();
        // Existing files are written too, so options added by an update show up in them.
        try {
            Files.createDirectories(path.getParent());
            try (Writer writer = Files.newBufferedWriter(path)) {
                GSON.toJson(instance, writer);
            }
        } catch (IOException e) {
            DurabilityGuard.LOGGER.warn("Could not write {}", path, e);
        }
    }

    private void sanitize() {
        minimumDurability = Math.max(1, minimumDurability);
        warnAtDurability = Math.max(0, warnAtDurability);
        warnAtLeast = Math.max(0, warnAtLeast);
        warnAtPercent = Math.clamp(warnAtPercent, 0.0, 100.0);
        warningStrength = Math.clamp(warningStrength, 0.0, 1.0);
        exemptMaxDurability = Math.max(0, exemptMaxDurability);
    }
}

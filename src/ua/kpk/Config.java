package ua.kpk;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import net.fabricmc.loader.api.FabricLoader;

import java.nio.file.Files;
import java.nio.file.Path;

/** config/kpk.json */
public final class Config {
    public boolean drawAnimation = true, bootAnimation = true, wipeAnimation = true, putAwayAnimation = true;
    public boolean weatherDrops = true, sounds = true, menuOnTablet = true, mapKeyOpensTablet = true, showOthers = true;
    /** Tablet size in percent. */
    public int size = 100;
    /** File name in config/kpk-backgrounds, "" for the plain dark display. */
    public String background = "";
    public boolean waveAnimation = true;
    public boolean capeSignal = true;
    public boolean minimapTablet = false;
    public boolean backpack = true;

    private static final Gson GSON = new GsonBuilder().setPrettyPrinting().create();
    private static Config current;

    private static Path file() {
        return FabricLoader.getInstance().getConfigDir().resolve("kpk.json");
    }

    public static Config get() {
        if (current == null) {
            try {
                if (Files.exists(file())) current = GSON.fromJson(Files.readString(file()), Config.class);
            } catch (Exception e) {
                KpkClient.LOG.warn("Cannot read {}, using defaults", file(), e);
            }
            if (current == null) current = new Config();
            current.size = Math.clamp(current.size, 70, 130);
            current.save();
        }
        return current;
    }

    void save() {
        try {
            Files.writeString(file(), GSON.toJson(this));
        } catch (Exception e) {
            KpkClient.LOG.warn("Cannot write {}", file(), e);
        }
    }
}

package com.hzmine.bot;

import org.bukkit.configuration.file.YamlConfiguration;

import java.io.File;
import java.util.*;

public class PinsReader {

    public static class PinData {
        public final String current;
        public final List<String> unlocked;

        public PinData(String current, List<String> unlocked) {
            this.current = current;
            this.unlocked = unlocked;
        }
    }

    private final File file;

    public PinsReader(File pinsFolder) {
        // поддерживаем оба имени: playerdata.yml и players.txt
        File a = new File(pinsFolder, "playerdata.yml");
        File b = new File(pinsFolder, "players.txt");
        this.file = a.exists() ? a : b;
    }

    public PinData read(String uuid) {
        if (file == null || !file.exists()) return new PinData("—", Collections.emptyList());

        YamlConfiguration yml = YamlConfiguration.loadConfiguration(file);
        String path = "players." + uuid;
        if (!yml.contains(path)) return new PinData("—", Collections.emptyList());

        String current = yml.getString(path + ".current", "—");
        List<String> unlocked = yml.getStringList(path + ".unlocked");
        return new PinData(current, unlocked);
    }
}

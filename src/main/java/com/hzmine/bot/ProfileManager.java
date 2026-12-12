package com.hzmine.bot;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.reflect.TypeToken;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.configuration.file.YamlConfiguration;

import java.io.File;
import java.io.FileReader;
import java.io.FileWriter;
import java.lang.reflect.Type;
import java.util.*;

public class ProfileManager {
    private final File dataFolder;
    private final File linksFile;
    private final File profilesFile;
    private final Gson gson = new GsonBuilder().setPrettyPrinting().create();

    private Map<String, String> links = new HashMap<>();        // nick -> code
    private Map<String, Profile> profiles = new HashMap<>();    // telegram_id -> profile

    public ProfileManager(File dataFolder) {
        this.dataFolder = dataFolder;
        linksFile = new File(dataFolder, "links.json");
        profilesFile = new File(dataFolder, "profiles.json");
        load();
    }

    public void saveLinkCode(String nick, String code) {
        links.put(nick, code);
        saveLinks();
    }

    public String consumeCode(String code) {
        String foundNick = null;
        for (var e : links.entrySet()) {
            if (e.getValue().equals(code)) {
                foundNick = e.getKey();
                break;
            }
        }
        if (foundNick != null) {
            links.remove(foundNick);
            saveLinks();
        }
        return foundNick;
    }

    public void link(String telegramId, String nick, String uuid) {
        // Если профиль уже есть — сохраняем его токен, если нет — создаём новый
        Profile existing = profiles.get(telegramId);
        String token = (existing != null && existing.token != null)
                ? existing.token
                : UUID.randomUUID().toString().replace("-", "");

        profiles.put(telegramId, new Profile(nick, uuid, token));
        saveProfiles();
    }

    public Profile getProfile(String telegramId) {
        return profiles.get(telegramId);
    }

    /** Возвращает постоянный токен игрока (или создаёт, если его нет) */
    public String getOrCreateToken(String telegramId) {
        Profile p = profiles.get(telegramId);
        if (p == null) return null;
        if (p.token == null || p.token.isBlank()) {
            p.token = UUID.randomUUID().toString().replace("-", "");
            saveProfiles();
        }
        return p.token;
    }

    /** Ищет профиль по токену (постоянному) */
    public Profile getProfileByToken(String token) {
        if (token == null) return null;
        for (Profile p : profiles.values()) {
            if (token.equals(p.token)) return p;
        }
        return null;
    }

    public List<String> getUnlockedPins(String uuid) {
        List<String> result = new ArrayList<>();
        try {
            File pinsFolder = new File(dataFolder.getParentFile(), "Pins");
            File playerdata = new File(pinsFolder, "playerdata.yml");
            if (!playerdata.exists()) return result;

            YamlConfiguration yaml = YamlConfiguration.loadConfiguration(playerdata);
            ConfigurationSection player = yaml.getConfigurationSection("players." + uuid);
            if (player == null) return result;

            List<String> unlocked = player.getStringList("unlocked");
            if (unlocked != null) result.addAll(unlocked);
        } catch (Exception e) {
            e.printStackTrace();
        }
        return result;
    }

    private void load() {
        try {
            if (linksFile.exists()) {
                Type t = new TypeToken<Map<String, String>>(){}.getType();
                links = gson.fromJson(new FileReader(linksFile), t);
                if (links == null) links = new HashMap<>();
            }
            if (profilesFile.exists()) {
                Type t = new TypeToken<Map<String, Profile>>(){}.getType();
                profiles = gson.fromJson(new FileReader(profilesFile), t);
                if (profiles == null) profiles = new HashMap<>();
            }
        } catch (Exception e) {
            e.printStackTrace();
        }
    }

    private void saveLinks() {
        try (FileWriter w = new FileWriter(linksFile)) { gson.toJson(links, w); }
        catch (Exception e) { e.printStackTrace(); }
    }

    private void saveProfiles() {
        try (FileWriter w = new FileWriter(profilesFile)) { gson.toJson(profiles, w); }
        catch (Exception e) { e.printStackTrace(); }
    }

    public static class Profile {
        public String nick;
        public String uuid;
        public String token;
        public Profile(String nick, String uuid, String token) {
            this.nick = nick;
            this.uuid = uuid;
            this.token = token;
        }
    }
}

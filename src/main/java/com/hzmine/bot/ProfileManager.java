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
import java.util.concurrent.ConcurrentHashMap;

public class ProfileManager {
    private final File dataFolder;
    private final File linksFile;
    private final File profilesFile;
    private final Gson gson = new GsonBuilder().setPrettyPrinting().create();

    private Map<String, String> links = new HashMap<>();        // nick -> code
    private Map<String, Profile> profiles = new HashMap<>();    // telegram_id -> profile

    // token -> [telegramId, expireTime]
    private final Map<String, TokenData> tokens = new ConcurrentHashMap<>();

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
        profiles.put(telegramId, new Profile(nick, uuid));
        saveProfiles();
    }

    public Profile getProfile(String telegramId) {
        return profiles.get(telegramId);
    }

    /** Создаёт одноразовый токен для доступа к веб-профилю (живёт 5 минут) */
    public String createToken(String telegramId) {
        String token = UUID.randomUUID().toString().replace("-", "");
        tokens.put(token, new TokenData(telegramId, System.currentTimeMillis() + 5 * 60 * 1000));
        return token;
    }

    /** Проверяет токен и возвращает telegramId, если он валиден и не истёк */
    public String verifyToken(String token) {
        if (token == null) return null;
        TokenData data = tokens.get(token);
        if (data == null) return null;
        if (System.currentTimeMillis() > data.expireTime) {
            tokens.remove(token);
            return null;
        }
        // Одноразовый: удаляем после использования
        tokens.remove(token);
        return data.telegramId;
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
        public Profile(String nick, String uuid) { this.nick = nick; this.uuid = uuid; }
    }

    private static class TokenData {
        final String telegramId;
        final long expireTime;
        TokenData(String telegramId, long expireTime) {
            this.telegramId = telegramId;
            this.expireTime = expireTime;
        }
    }
}

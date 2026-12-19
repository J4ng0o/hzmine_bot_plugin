package com.hzmine.bot;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.reflect.TypeToken;

import java.io.File;
import java.io.FileReader;
import java.io.FileWriter;
import java.lang.reflect.Type;
import java.nio.charset.StandardCharsets;
import java.util.*;
import java.util.concurrent.ConcurrentHashMap;

public class ProfileManager {

    public static class Profile {
        public String uuid;
        public String nick;
        public long linkedAt;

        public Profile() {}

        public Profile(String uuid, String nick) {
            this.uuid = uuid;
            this.nick = nick;
            this.linkedAt = System.currentTimeMillis();
        }
    }

    private final File file;
    private final Gson gson = new GsonBuilder().setPrettyPrinting().create();

    // telegramId -> Profile
    private final Map<Long, Profile> byTelegram = new ConcurrentHashMap<>();
    // uuid -> telegramId
    private final Map<String, Long> byUuid = new ConcurrentHashMap<>();

    public ProfileManager(File dataFolder) {
        this.file = new File(dataFolder, "profiles.json");
        load();
    }

    private void load() {
        if (!file.exists()) return;
        try (FileReader reader = new FileReader(file, StandardCharsets.UTF_8)) {
            Type type = new TypeToken<Map<String, Profile>>() {}.getType();
            Map<String, Profile> raw = gson.fromJson(reader, type);
            if (raw == null) return;
            for (Map.Entry<String, Profile> e : raw.entrySet()) {
                long tgId = Long.parseLong(e.getKey());
                Profile p = e.getValue();
                byTelegram.put(tgId, p);
                byUuid.put(p.uuid, tgId);
            }
        } catch (Exception e) {
            System.out.println("!!! Ошибка загрузки profiles.json: " + e);
        }
    }

    public synchronized void save() {
        try {
            Map<String, Profile> raw = new LinkedHashMap<>();
            for (Map.Entry<Long, Profile> e : byTelegram.entrySet()) {
                raw.put(String.valueOf(e.getKey()), e.getValue());
            }
            try (FileWriter writer = new FileWriter(file, StandardCharsets.UTF_8)) {
                gson.toJson(raw, writer);
            }
        } catch (Exception e) {
            System.out.println("!!! Ошибка сохранения profiles.json: " + e);
        }
    }

    /**
     * Привязывает UUID/ник к telegramId. Перезаписывает старые связи.
     */
    public synchronized Profile link(long telegramId, String uuid, String nick) {
        // Убираем старую привязку этого UUID к другому телеграму
        Long oldTg = byUuid.get(uuid);
        if (oldTg != null && oldTg != telegramId) {
            byTelegram.remove(oldTg);
        }
        // Убираем старую привязку этого телеграма к другому UUID
        Profile old = byTelegram.get(telegramId);
        if (old != null) {
            byUuid.remove(old.uuid);
        }

        Profile p = new Profile(uuid, nick);
        byTelegram.put(telegramId, p);
        byUuid.put(uuid, telegramId);
        save();
        return p;
    }

    public Profile getByTelegram(long telegramId) {
        return byTelegram.get(telegramId);
    }

    public Long getTelegramByUuid(String uuid) {
        return byUuid.get(uuid);
    }

    public synchronized void unlink(long telegramId) {
        Profile p = byTelegram.remove(telegramId);
        if (p != null) {
            byUuid.remove(p.uuid);
            save();
        }
    }
}

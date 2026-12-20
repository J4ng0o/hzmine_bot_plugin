package com.hzmine.bot;

import org.bukkit.command.Command;
import org.bukkit.command.CommandSender;
import org.bukkit.entity.Player;
import org.bukkit.plugin.java.JavaPlugin;
import org.telegram.telegrambots.bots.DefaultBotOptions;
import org.telegram.telegrambots.meta.TelegramBotsApi;
import org.telegram.telegrambots.updatesreceivers.DefaultBotSession;

import java.io.File;
import java.net.URL;
import java.util.Enumeration;
import java.util.jar.JarEntry;
import java.util.jar.JarFile;

public class HZMinePlugin extends JavaPlugin {

    private HZMineBot bot;
    private ProfileManager profileManager;
    private LinkCodeManager linkCodeManager;
    private PinsReader pinsReader;
    private PassportGenerator passportGenerator;

    @Override
    public void onEnable() {
        saveDefaultConfig();

        // wiki.json
        if (getResource("wiki.json") != null) {
            saveResource("wiki.json", false);
        } else {
            getLogger().warning("В JAR нет ресурса wiki.json — пропускаю.");
        }

        // Все картинки из images/
        copyAllImages();

        // Все модели из models/
        copyAllModels();

        // Шрифт CHAOS16 (поддерживаем и .otf, и .ttf)
        boolean fontCopied = false;
        for (String font : new String[]{"fonts/chaos16.otf", "fonts/chaos16.ttf"}) {
            if (getResource(font) != null) {
                saveResource(font, false);
                fontCopied = true;
            }
        }
        if (!fontCopied) {
            getLogger().warning("В JAR нет fonts/chaos16.otf или .ttf — будет использован SansSerif.");
        }

        // Менеджеры
        profileManager = new ProfileManager(getDataFolder());
        linkCodeManager = new LinkCodeManager();

        File pinsFolder = new File(getDataFolder().getParentFile(), "Pins");
        pinsReader = new PinsReader(pinsFolder);

        passportGenerator = new PassportGenerator(new File(getDataFolder(), "images"));

        // Камера для рендера модели
        passportGenerator.setCamera(
                getConfig().getDouble("passport.render.yaw", -25),
                getConfig().getDouble("passport.render.pitch", 10),
                getConfig().getDouble("passport.render.roll", 5),
                getConfig().getDouble("passport.render.zoom", 1.15),
                getConfig().getDouble("passport.render.offset-x", 0),
                getConfig().getDouble("passport.render.offset-y", 0)
        );

        String token = getConfig().getString("bot-token", "");
        long adminId = getConfig().getLong("admin-id", 0);

        if (token == null || token.isBlank() || token.equals("ВСТАВЬ_СЮДА_ТОКЕН")) {
            getLogger().severe("!!! BOT_TOKEN не задан в config.yml. Плагин не запущен.");
            return;
        }

        try {
            TelegramBotsApi api = new TelegramBotsApi(DefaultBotSession.class);
            bot = new HZMineBot(new DefaultBotOptions(), token, adminId, getDataFolder(),
                    profileManager, linkCodeManager, pinsReader, passportGenerator);
            api.registerBot(bot);
            getLogger().info("HZMineBot успешно запущен!");
        } catch (Exception e) {
            getLogger().severe("!!! Ошибка запуска бота: " + e.getMessage());
            e.printStackTrace();
        }
    }

    private void copyAllImages() {
        boolean copiedFromJar = false;

        try {
            URL url = getClass().getProtectionDomain().getCodeSource().getLocation();
            File source = new File(url.toURI());

            if (source.isFile() && source.getName().endsWith(".jar")) {
                try (JarFile jar = new JarFile(source)) {
                    Enumeration<JarEntry> entries = jar.entries();
                    while (entries.hasMoreElements()) {
                        JarEntry entry = entries.nextElement();
                        String name = entry.getName();
                        if (entry.isDirectory()) continue;
                        if (!name.startsWith("images/")) continue;

                        File target = new File(getDataFolder(), name);
                        if (!target.exists()) {
                            saveResource(name, false);
                        }
                    }
                    copiedFromJar = true;
                }
            }
        } catch (Exception e) {
            getLogger().warning("Не удалось перечислить ресурсы JAR: " + e.getMessage());
        }

        if (!copiedFromJar) {
            String[] images = {
                    "hello.png", "donate.png", "apply.png", "rules.png",
                    "wiki.png", "sis.jpg", "passport.png",
                    "welcome.png", "ghost.png", "eagle.png", "hzmine_plus.png",
                    "pumpkin.png", "beta_tester.png", "nox_drift.png",
                    "hoverboard.png", "broom.png", "angry.png", "letter.png",
                    "personal.png", "admin.png", "check.png"
            };
            for (String img : images) {
                String path = "images/" + img;
                if (getResource(path) != null) {
                    File target = new File(getDataFolder(), path);
                    if (!target.exists()) {
                        saveResource(path, false);
                    }
                }
            }
        }
    }

    private void copyAllModels() {
        boolean copiedFromJar = false;

        try {
            URL url = getClass().getProtectionDomain().getCodeSource().getLocation();
            File source = new File(url.toURI());

            if (source.isFile() && source.getName().endsWith(".jar")) {
                try (JarFile jar = new JarFile(source)) {
                    Enumeration<JarEntry> entries = jar.entries();
                    while (entries.hasMoreElements()) {
                        JarEntry entry = entries.nextElement();
                        String name = entry.getName();
                        if (entry.isDirectory()) continue;
                        if (!name.startsWith("models/")) continue;

                        File target = new File(getDataFolder(), name);
                        if (!target.exists()) {
                            saveResource(name, false);
                        }
                    }
                    copiedFromJar = true;
                }
            }
        } catch (Exception e) {
            getLogger().warning("Не удалось перечислить models/ в JAR: " + e.getMessage());
        }

        if (!copiedFromJar) {
            String[] models = {"passport.obj", "passport.mtl", "cube.obj"};
            for (String m : models) {
                String path = "models/" + m;
                if (getResource(path) != null) {
                    File target = new File(getDataFolder(), path);
                    if (!target.exists()) {
                        saveResource(path, false);
                    }
                }
            }
        }
    }

    @Override
    public boolean onCommand(CommandSender sender, Command command, String label, String[] args) {
        if (!command.getName().equalsIgnoreCase("link")) return false;
        if (!(sender instanceof Player player)) {
            sender.sendMessage("Команда только для игроков.");
            return true;
        }
        String code = linkCodeManager.generate(player.getUniqueId().toString(), player.getName());
        player.sendMessage("§aТвой код для привязки Telegram: §e" + code);
        player.sendMessage("§7Отправь его боту в Telegram в течение 5 минут. Код виден только тебе.");
        return true;
    }

    @Override
    public void onDisable() {
        getLogger().info("HZMineBot выключен.");
    }
}

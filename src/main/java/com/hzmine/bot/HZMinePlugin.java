package com.hzmine.bot;

import org.bukkit.plugin.java.JavaPlugin;
import org.telegram.telegrambots.bots.DefaultBotOptions;
import org.telegram.telegrambots.meta.TelegramBotsApi;
import org.telegram.telegrambots.updatesreceivers.DefaultBotSession;

public class HZMinePlugin extends JavaPlugin {

    private HZMineBot bot;
    private ProfileManager profileManager;

    @Override
    public void onEnable() {
        saveDefaultConfig();
        saveResource("wiki.json", false);
        for (String img : new String[]{"hello.png", "donate.png", "apply.png", "rules.png", "wiki.png", "sis.jpg"}) {
            saveResource("images/" + img, false);
        }

        // --- Сохраняем файлы веб-страницы на диск (один раз) ---
        saveResource("webapp/index.html", false);
        saveResource("webapp/bg.jpg", false);
        saveResource("webapp/logo.png", false);

        profileManager = new ProfileManager(getDataFolder());

        String token = getConfig().getString("bot-token", "");
        long adminId = getConfig().getLong("admin-id", 0);
        String webappUrl = getConfig().getString("webapp-url", "");
        int httpPort = getConfig().getInt("http-port", 8080);

        // --- ОТЛАДКА: смотрим, что реально прочитано из config.yml ---
        getLogger().info("DEBUG: config webapp-url = " + webappUrl);
        getLogger().info("DEBUG: config http-port = " + httpPort);

        if (token == null || token.isBlank() || token.equals("ВСТАВЬ_СЮДА_ТОКЕН")) {
            getLogger().severe("!!! BOT_TOKEN не задан в config.yml. Плагин не запущен.");
            return;
        }

        getCommand("link").setExecutor(new LinkCommand(profileManager));

        try {
            TelegramBotsApi api = new TelegramBotsApi(DefaultBotSession.class);
            bot = new HZMineBot(new DefaultBotOptions(), token, adminId, getDataFolder(),
                    profileManager, webappUrl);
            api.registerBot(bot);
            getLogger().info("HZMineBot успешно запущен!");

            WebServer.start(httpPort, profileManager, token, this);
        } catch (Exception e) {
            getLogger().severe("!!! Ошибка запуска бота: " + e.getMessage());
            e.printStackTrace();
        }
    }

    @Override
    public void onDisable() {
        WebServer.stop();
        getLogger().info("HZMineBot выключен.");
    }
}

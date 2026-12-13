package com.hzmine.bot;

import org.bukkit.plugin.java.JavaPlugin;
import org.telegram.telegrambots.bots.DefaultBotOptions;
import org.telegram.telegrambots.meta.TelegramBotsApi;
import org.telegram.telegrambots.updatesreceivers.DefaultBotSession;

public class HZMinePlugin extends JavaPlugin {

    private HZMineBot bot;

    @Override
    public void onEnable() {
        saveDefaultConfig();

        // Распаковываем wiki.json и images/ из jar в папку плагина (если их там нет)
        saveResource("wiki.json", false);
        for (String img : new String[]{"hello.png", "donate.png", "apply.png", "rules.png", "wiki.png", "sis.jpg"}) {
            saveResource("images/" + img, false);
        }

        String token = getConfig().getString("bot-token", "");
        long adminId = getConfig().getLong("admin-id", 0);

        if (token == null || token.isBlank() || token.equals("ВСТАВЬ_СЮДА_ТОКЕН")) {
            getLogger().severe("!!! BOT_TOKEN не задан в config.yml. Плагин не запущен.");
            return;
        }

        try {
            TelegramBotsApi api = new TelegramBotsApi(DefaultBotSession.class);
            bot = new HZMineBot(new DefaultBotOptions(), token, adminId, getDataFolder());
            api.registerBot(bot);
            getLogger().info("HZMineBot успешно запущен!");
        } catch (Exception e) {
            getLogger().severe("!!! Ошибка запуска бота: " + e.getMessage());
            e.printStackTrace();
        }
    }

    @Override
    public void onDisable() {
        getLogger().info("HZMineBot выключен.");
    }
}

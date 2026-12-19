package com.hzmine.bot;

import org.bukkit.command.Command;
import org.bukkit.command.CommandSender;
import org.bukkit.entity.Player;
import org.bukkit.plugin.java.JavaPlugin;
import org.telegram.telegrambots.bots.DefaultBotOptions;
import org.telegram.telegrambots.meta.TelegramBotsApi;
import org.telegram.telegrambots.updatesreceivers.DefaultBotSession;

public class HZMinePlugin extends JavaPlugin {

    private HZMineBot bot;
    private ProfileManager profileManager;
    private LinkCodeManager linkCodeManager;

    @Override
    public void onEnable() {
        saveDefaultConfig();

        saveResource("wiki.json", false);
        for (String img : new String[]{"hello.png", "donate.png", "apply.png", "rules.png", "wiki.png", "sis.jpg"}) {
            saveResource("images/" + img, false);
        }

        profileManager = new ProfileManager(getDataFolder());
        linkCodeManager = new LinkCodeManager();

        String token = getConfig().getString("bot-token", "");
        long adminId = getConfig().getLong("admin-id", 0);

        if (token == null || token.isBlank() || token.equals("ВСТАВЬ_СЮДА_ТОКЕН")) {
            getLogger().severe("!!! BOT_TOKEN не задан в config.yml. Плагин не запущен.");
            return;
        }

        try {
            TelegramBotsApi api = new TelegramBotsApi(DefaultBotSession.class);
            bot = new HZMineBot(new DefaultBotOptions(), token, adminId, getDataFolder(), profileManager, linkCodeManager);
            api.registerBot(bot);
            getLogger().info("HZMineBot успешно запущен!");
        } catch (Exception e) {
            getLogger().severe("!!! Ошибка запуска бота: " + e.getMessage());
            e.printStackTrace();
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

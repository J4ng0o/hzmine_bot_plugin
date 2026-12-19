package com.hzmine.bot;

import org.bukkit.command.Command;
import org.bukkit.command.CommandSender;
import org.bukkit.entity.Player;
import org.bukkit.plugin.java.JavaPlugin;
import org.telegram.telegrambots.bots.DefaultBotOptions;
import org.telegram.telegrambots.meta.TelegramBotsApi;
import org.telegram.telegrambots.updatesreceivers.DefaultBotSession;

import java.io.File;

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

        // Картинки — безопасно, чтобы плагин не падал, если чего-то нет
        String[] images = {
                "hello.png", "donate.png", "apply.png", "rules.png",
                "wiki.png", "sis.jpg", "passport.png", "hzmine_plus.png"
        };
        for (String img : images) {
            String path = "images/" + img;
            if (getResource(path) != null) {
                saveResource(path, false);
            } else {
                getLogger().warning("В JAR нет ресурса " + path + " — пропускаю.");
            }
        }

        // Менеджеры
        profileManager = new ProfileManager(getDataFolder());
        linkCodeManager = new LinkCodeManager();

        // Пины: plugins/Pins/playerdata.yml (или players.txt)
        File pinsFolder = new File(getDataFolder().getParentFile(), "Pins");
        pinsReader = new PinsReader(pinsFolder);

        // Генератор паспорта
        passportGenerator = new PassportGenerator(new File(getDataFolder(), "images"));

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

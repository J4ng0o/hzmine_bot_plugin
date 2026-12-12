package com.hzmine.bot;

import org.bukkit.command.Command;
import org.bukkit.command.CommandExecutor;
import org.bukkit.command.CommandSender;
import org.bukkit.entity.Player;

import java.util.Random;

public class LinkCommand implements CommandExecutor {
    private final ProfileManager pm;
    private final Random random = new Random();

    public LinkCommand(ProfileManager pm) { this.pm = pm; }

    @Override
    public boolean onCommand(CommandSender sender, Command cmd, String label, String[] args) {
        if (!(sender instanceof Player player)) {
            sender.sendMessage("Только для игроков.");
            return true;
        }
        String nick = player.getName();
        String code = "HZ-" + (1000 + random.nextInt(9000));
        pm.saveLinkCode(nick, code);
        player.sendMessage("§aТвой код для привязки: §e" + code);
        player.sendMessage("§7Отправь его боту в Telegram.");
        return true;
    }
}

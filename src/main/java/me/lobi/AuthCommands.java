package me.lobi;

import org.bukkit.ChatColor;
import org.bukkit.command.Command;
import org.bukkit.command.CommandExecutor;
import org.bukkit.command.CommandSender;
import org.bukkit.entity.Player;

public class AuthCommands implements CommandExecutor {

    private final LobiPlugin plugin;
    private final AuthManager auth;

    public AuthCommands(LobiPlugin plugin, AuthManager auth) {
        this.plugin = plugin;
        this.auth = auth;
    }

    @Override
    public boolean onCommand(CommandSender sender, Command cmd, String label, String[] args) {
        if (!(sender instanceof Player p)) {
            sender.sendMessage("Bu komut sadece oyuncular içindir.");
            return true;
        }

        if (cmd.getName().equalsIgnoreCase("register")) {
            if (auth.isRegistered(p.getUniqueId())) {
                p.sendMessage(ChatColor.RED + "Zaten kayıtlısın! /login <şifre>");
                return true;
            }
            if (args.length != 2) {
                p.sendMessage(ChatColor.YELLOW + "Kullanım: /register <şifre> <şifre tekrar>");
                return true;
            }
            int min = plugin.getConfig().getInt("auth.min-password-length", 4);
            if (args[0].length() < min) {
                p.sendMessage(ChatColor.RED + "Şifre en az " + min + " karakter olmalı.");
                return true;
            }
            if (!args[0].equals(args[1])) {
                p.sendMessage(ChatColor.RED + "Şifreler uyuşmuyor!");
                return true;
            }
            auth.register(p.getUniqueId(), p.getName(), args[0]);
            auth.setLoggedIn(p.getUniqueId(), true);
            p.sendMessage(ChatColor.GREEN + "Başarıyla kayıt oldun ve giriş yaptın!");
            return true;
        }

        if (cmd.getName().equalsIgnoreCase("login")) {
            if (!auth.isRegistered(p.getUniqueId())) {
                p.sendMessage(ChatColor.RED + "Önce kayıt olmalısın! /register <şifre> <şifre>");
                return true;
            }
            if (auth.isLoggedIn(p.getUniqueId())) {
                p.sendMessage(ChatColor.YELLOW + "Zaten giriş yaptın.");
                return true;
            }
            if (args.length != 1) {
                p.sendMessage(ChatColor.YELLOW + "Kullanım: /login <şifre>");
                return true;
            }
            if (auth.checkPassword(p.getUniqueId(), args[0])) {
                auth.setLoggedIn(p.getUniqueId(), true);
                p.sendMessage(ChatColor.GREEN + "Giriş başarılı, hoş geldin!");
            } else {
                p.sendMessage(ChatColor.RED + "Yanlış şifre!");
            }
            return true;
        }
        return false;
    }
}

package me.lobi.npc;

import org.bukkit.ChatColor;
import org.bukkit.Location;
import org.bukkit.command.Command;
import org.bukkit.command.CommandExecutor;
import org.bukkit.command.CommandSender;
import org.bukkit.command.TabCompleter;
import org.bukkit.entity.Player;

import java.util.ArrayList;
import java.util.List;

public class NpcCommands implements CommandExecutor, TabCompleter {

    private final NpcManager npcs;

    public NpcCommands(NpcManager npcs) {
        this.npcs = npcs;
    }

    private void help(CommandSender s) {
        s.sendMessage(ChatColor.GOLD + "--- NPC Komutları ---");
        s.sendMessage(ChatColor.YELLOW + "/lobinpc ekle <id>" + ChatColor.GRAY + " - bulunduğun yere NPC koy");
        s.sendMessage(ChatColor.YELLOW + "/lobinpc sil <id>" + ChatColor.GRAY + " - NPC'yi kaldır");
        s.sendMessage(ChatColor.YELLOW + "/lobinpc liste" + ChatColor.GRAY + " - NPC'leri listele");
        s.sendMessage(ChatColor.YELLOW + "/lobinpc yenile" + ChatColor.GRAY + " - NPC'leri yeniden oluştur");
    }

    @Override
    public boolean onCommand(CommandSender s, Command cmd, String label, String[] a) {
        if (a.length == 0) {
            help(s);
            return true;
        }

        switch (a[0].toLowerCase()) {
            case "ekle" -> {
                if (!(s instanceof Player p)) {
                    s.sendMessage("Bu komut sadece oyuncular içindir.");
                    return true;
                }
                if (a.length != 2) {
                    s.sendMessage(ChatColor.YELLOW + "Kullanım: /lobinpc ekle <id>");
                    return true;
                }
                String id = a[1].toLowerCase();
                if (!NpcManager.validId(id)) {
                    s.sendMessage(ChatColor.RED + "ID: a-z, 0-9, _ ve - (en fazla 16 karakter).");
                    return true;
                }
                // sana bakacak şekilde yerleştir
                Location l = p.getLocation();
                l.setYaw(l.getYaw() + 180f);
                l.setPitch(0f);
                if (!npcs.add(id, l)) {
                    s.sendMessage(ChatColor.RED + "Bu ID ile bir NPC zaten var.");
                    return true;
                }
                s.sendMessage(ChatColor.GREEN + id + " NPC'si yerleştirildi.");
            }
            case "sil" -> {
                if (a.length != 2) {
                    s.sendMessage(ChatColor.YELLOW + "Kullanım: /lobinpc sil <id>");
                    return true;
                }
                if (!npcs.remove(a[1].toLowerCase())) {
                    s.sendMessage(ChatColor.RED + "Böyle bir NPC yok.");
                    return true;
                }
                s.sendMessage(ChatColor.GREEN + a[1] + " NPC'si kaldırıldı.");
            }
            case "liste" -> {
                if (npcs.ids().isEmpty()) {
                    s.sendMessage(ChatColor.GRAY + "Hiç NPC yok.");
                    return true;
                }
                s.sendMessage(ChatColor.GOLD + "NPC'ler: " + ChatColor.WHITE + String.join(", ", npcs.ids()));
            }
            case "yenile" -> {
                npcs.reload();
                s.sendMessage(ChatColor.GREEN + "NPC'ler yenilendi.");
            }
            default -> help(s);
        }
        return true;
    }

    @Override
    public List<String> onTabComplete(CommandSender s, Command cmd, String label, String[] a) {
        List<String> out = new ArrayList<>();
        if (a.length == 1) {
            out.addAll(List.of("ekle", "sil", "liste", "yenile"));
        } else if (a.length == 2 && a[0].equalsIgnoreCase("sil")) {
            out.addAll(npcs.ids());
        }
        String last = a[a.length - 1].toLowerCase();
        out.removeIf(x -> !x.toLowerCase().startsWith(last));
        return out;
    }
}

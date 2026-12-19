package me.lobi;

import org.bukkit.Bukkit;
import org.bukkit.ChatColor;
import org.bukkit.entity.Player;
import org.bukkit.scheduler.BukkitTask;
import org.bukkit.scoreboard.Criteria;
import org.bukkit.scoreboard.DisplaySlot;
import org.bukkit.scoreboard.Objective;
import org.bukkit.scoreboard.Scoreboard;
import org.bukkit.scoreboard.Team;

import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

public class LobbyScoreboard {

    private final LobiPlugin plugin;
    private final Map<UUID, Scoreboard> boards = new ConcurrentHashMap<>();
    private BukkitTask task;

    public LobbyScoreboard(LobiPlugin plugin) {
        this.plugin = plugin;
    }

    public void start() {
        long ticks = plugin.getConfig().getLong("scoreboard.update-ticks", 20L);
        task = Bukkit.getScheduler().runTaskTimer(plugin, () -> {
            for (Player p : Bukkit.getOnlinePlayers()) update(p);
        }, 20L, ticks);
    }

    public void stop() {
        if (task != null) task.cancel();
        for (Player p : Bukkit.getOnlinePlayers()) remove(p);
    }

    /** Config yenilenince tahtaları baştan kur. */
    public void reload() {
        for (Player p : Bukkit.getOnlinePlayers()) remove(p);
        for (Player p : Bukkit.getOnlinePlayers()) update(p);
    }

    private boolean inLobby(Player p) {
        return p.getWorld().getName().equalsIgnoreCase(plugin.getConfig().getString("world", "lobi"));
    }

    public void remove(Player p) {
        if (boards.remove(p.getUniqueId()) != null && p.isOnline()) {
            p.setScoreboard(Bukkit.getScoreboardManager().getMainScoreboard());
        }
    }

    public void update(Player p) {
        if (!inLobby(p)) {
            remove(p);
            return;
        }

        List<String> lines = plugin.getConfig().getStringList("scoreboard.lines");
        if (lines.size() > 15) lines = lines.subList(0, 15); // en fazla 15 satır
        final int count = lines.size();
        Scoreboard sb = boards.computeIfAbsent(p.getUniqueId(), k -> create(count));
        if (p.getScoreboard() != sb) p.setScoreboard(sb);

        int online = p.getWorld().getPlayers().size();
        for (int i = 0; i < count; i++) {
            Team t = sb.getTeam("line" + i);
            if (t == null) continue;
            String text = lines.get(i)
                    .replace("%player%", p.getName())
                    .replace("%online%", String.valueOf(online))
                    .replace("%total%", String.valueOf(Bukkit.getOnlinePlayers().size()))
                    .replace("%ping%", String.valueOf(p.getPing()));
            t.setPrefix(ChatColor.translateAlternateColorCodes('&', text));
        }
    }

    private Scoreboard create(int lineCount) {
        Scoreboard sb = Bukkit.getScoreboardManager().getNewScoreboard();
        String title = ChatColor.translateAlternateColorCodes('&',
                plugin.getConfig().getString("scoreboard.title", "&6LOBİ"));
        Objective obj = sb.registerNewObjective("lobi", Criteria.DUMMY, title);
        obj.setDisplaySlot(DisplaySlot.SIDEBAR);

        for (int i = 0; i < lineCount; i++) {
            String entry = ChatColor.COLOR_CHAR + Integer.toHexString(i); // her satıra benzersiz görünmez entry
            Team team = sb.registerNewTeam("line" + i);
            team.addEntry(entry);
            obj.getScore(entry).setScore(lineCount - i);
        }
        return sb;
    }
}

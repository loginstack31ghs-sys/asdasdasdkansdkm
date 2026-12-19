package me.lobi;

import org.bukkit.Location;
import org.bukkit.World;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.player.PlayerChangedWorldEvent;
import org.bukkit.event.player.PlayerJoinEvent;
import org.bukkit.event.player.PlayerQuitEvent;
import org.bukkit.event.player.PlayerRespawnEvent;

public class LobbyListener implements Listener {

    private final LobiPlugin plugin;
    private final LobbyScoreboard scoreboard;

    public LobbyListener(LobiPlugin plugin, LobbyScoreboard scoreboard) {
        this.plugin = plugin;
        this.scoreboard = scoreboard;
    }

    /** Bu dünyada lobiye ışınlama yapılmaz mı? */
    private boolean isExcluded(World w) {
        return plugin.getConfig().getStringList("no-lobby-worlds").stream()
                .anyMatch(name -> name.equalsIgnoreCase(w.getName()));
    }

    /** Config'te bu dünya için doğma noktası varsa döner, yoksa null. */
    private Location getWorldSpawn(World w) {
        ConfigurationSection root = plugin.getConfig().getConfigurationSection("world-spawns");
        if (root == null) return null;

        for (String key : root.getKeys(false)) {
            if (!key.equalsIgnoreCase(w.getName())) continue;
            ConfigurationSection s = root.getConfigurationSection(key);
            if (s == null) return null;
            return new Location(
                    w,
                    s.getDouble("x"),
                    s.getDouble("y"),
                    s.getDouble("z"),
                    (float) s.getDouble("yaw"),
                    (float) s.getDouble("pitch"));
        }
        return null;
    }

    @EventHandler
    public void onJoin(PlayerJoinEvent e) {
        Player p = e.getPlayer();

        // pvp gibi dünyalardaysa lobiye atma, olduğu yerde kalsın
        if (isExcluded(p.getWorld())) {
            scoreboard.update(p);
            return;
        }

        Location spawn = plugin.getLobbySpawn();
        if (spawn == null) {
            plugin.getLogger().warning("Lobi dünyası bulunamadı! config.yml -> world ayarını kontrol et.");
            return;
        }
        p.teleport(spawn);
        scoreboard.update(p);
    }

    @EventHandler
    public void onRespawn(PlayerRespawnEvent e) {
        World deathWorld = e.getPlayer().getWorld();

        // pvp gibi dünyada öldüyse o dünyanın doğma noktasında doğsun
        if (isExcluded(deathWorld)) {
            Location custom = getWorldSpawn(deathWorld);
            e.setRespawnLocation(custom != null ? custom : deathWorld.getSpawnLocation());
            return;
        }

        Location spawn = plugin.getLobbySpawn();
        if (spawn != null) e.setRespawnLocation(spawn);
    }

    @EventHandler
    public void onWorldChange(PlayerChangedWorldEvent e) {
        scoreboard.update(e.getPlayer());
    }

    @EventHandler
    public void onQuit(PlayerQuitEvent e) {
        scoreboard.remove(e.getPlayer());
    }
}

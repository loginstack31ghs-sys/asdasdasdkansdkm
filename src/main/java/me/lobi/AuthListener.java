package me.lobi;

import org.bukkit.Bukkit;
import org.bukkit.ChatColor;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.entity.EntityDamageEvent;
import org.bukkit.event.entity.FoodLevelChangeEvent;
import org.bukkit.event.player.AsyncPlayerChatEvent;
import org.bukkit.event.player.PlayerCommandPreprocessEvent;
import org.bukkit.event.player.PlayerDropItemEvent;
import org.bukkit.event.player.PlayerInteractEvent;
import org.bukkit.event.player.PlayerJoinEvent;
import org.bukkit.event.player.PlayerMoveEvent;
import org.bukkit.event.player.PlayerQuitEvent;

import java.util.Set;

public class AuthListener implements Listener {

    private static final Set<String> ALLOWED = Set.of("/login", "/l", "/register", "/reg");

    private final LobiPlugin plugin;
    private final AuthManager auth;

    public AuthListener(LobiPlugin plugin, AuthManager auth) {
        this.plugin = plugin;
        this.auth = auth;
    }

    private boolean locked(Player p) { return !auth.isLoggedIn(p.getUniqueId()); }

    @EventHandler
    public void onJoin(PlayerJoinEvent e) {
        Player p = e.getPlayer();
        auth.setLoggedIn(p.getUniqueId(), false);

        if (auth.isRegistered(p.getUniqueId()))
            p.sendMessage(ChatColor.YELLOW + "Giriş yapmak için: /login <şifre>");
        else
            p.sendMessage(ChatColor.YELLOW + "Kayıt olmak için: /register <şifre> <şifre tekrar>");

        int timeout = plugin.getConfig().getInt("auth.login-timeout-seconds", 60);
        Bukkit.getScheduler().runTaskLater(plugin, () -> {
            if (p.isOnline() && locked(p))
                p.kickPlayer(ChatColor.RED + "Süre içinde giriş/kayıt yapmadın!");
        }, timeout * 20L);
    }

    @EventHandler
    public void onQuit(PlayerQuitEvent e) {
        auth.setLoggedIn(e.getPlayer().getUniqueId(), false);
    }

    @EventHandler(priority = EventPriority.LOWEST)
    public void onMove(PlayerMoveEvent e) {
        if (!locked(e.getPlayer())) return;
        if (e.getTo() == null) return;
        if (e.getFrom().getX() != e.getTo().getX()
                || e.getFrom().getY() != e.getTo().getY()
                || e.getFrom().getZ() != e.getTo().getZ()) {
            e.setCancelled(true);
        }
    }

    @EventHandler(priority = EventPriority.LOWEST)
    public void onCommand(PlayerCommandPreprocessEvent e) {
        if (!locked(e.getPlayer())) return;
        String cmd = e.getMessage().split(" ")[0].toLowerCase();
        if (!ALLOWED.contains(cmd)) {
            e.setCancelled(true);
            e.getPlayer().sendMessage(ChatColor.RED + "Önce giriş yapmalısın!");
        }
    }

    @EventHandler(priority = EventPriority.LOWEST)
    public void onChat(AsyncPlayerChatEvent e) {
        if (locked(e.getPlayer())) e.setCancelled(true);
    }

    @EventHandler(priority = EventPriority.LOWEST)
    public void onInteract(PlayerInteractEvent e) {
        if (locked(e.getPlayer())) e.setCancelled(true);
    }

    @EventHandler(priority = EventPriority.LOWEST)
    public void onDrop(PlayerDropItemEvent e) {
        if (locked(e.getPlayer())) e.setCancelled(true);
    }

    @EventHandler(priority = EventPriority.LOWEST)
    public void onDamage(EntityDamageEvent e) {
        if (e.getEntity() instanceof Player p && locked(p)) e.setCancelled(true);
    }

    @EventHandler(priority = EventPriority.LOWEST)
    public void onFood(FoodLevelChangeEvent e) {
        if (e.getEntity() instanceof Player p && locked(p)) e.setCancelled(true);
    }
}

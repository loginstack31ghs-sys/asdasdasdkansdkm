package me.lobi.npc;

import me.lobi.LobiPlugin;
import org.bukkit.Bukkit;
import org.bukkit.ChatColor;
import org.bukkit.Sound;
import org.bukkit.entity.Entity;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.entity.EntityDamageEvent;
import org.bukkit.event.player.PlayerInteractAtEntityEvent;
import org.bukkit.event.player.PlayerInteractEntityEvent;
import org.bukkit.event.player.PlayerQuitEvent;
import org.bukkit.inventory.EquipmentSlot;

import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

public class NpcListener implements Listener {

    private final LobiPlugin plugin;
    private final NpcManager npcs;
    private final Map<UUID, Long> cooldown = new HashMap<>();

    public NpcListener(LobiPlugin plugin, NpcManager npcs) {
        this.plugin = plugin;
        this.npcs = npcs;
    }

    /** NPC'ye sağ tık. */
    @EventHandler(priority = EventPriority.HIGH)
    public void onInteract(PlayerInteractEntityEvent e) {
        Entity clicked = e.getRightClicked();
        if (npcs.idOf(clicked) == null) return;

        e.setCancelled(true);
        if (e.getHand() != EquipmentSlot.HAND) return; // çift tetiklemeyi engelle

        Player p = e.getPlayer();

        if (!plugin.getAuth().isLoggedIn(p.getUniqueId())) {
            p.sendMessage(ChatColor.RED + "Önce giriş yapmalısın!");
            return;
        }

        long now = System.currentTimeMillis();
        Long last = cooldown.get(p.getUniqueId());
        if (last != null && now - last < 2000) return;
        cooldown.put(p.getUniqueId(), now);

        String cmd = plugin.getConfig().getString("npc.command", "mv tp %player% pvp")
                .replace("%player%", p.getName());
        if (plugin.getConfig().getBoolean("npc.run-as-console", true)) {
            Bukkit.dispatchCommand(Bukkit.getConsoleSender(), cmd);
        } else {
            p.performCommand(cmd);
        }

        String msg = plugin.getConfig().getString("npc.message", "");
        if (msg != null && !msg.isEmpty()) {
            p.sendMessage(ChatColor.translateAlternateColorCodes('&', msg));
        }
        p.playSound(p.getLocation(), Sound.ENTITY_ENDERMAN_TELEPORT, 1f, 1f);
    }

    /** Aynı tıklamanın "at entity" kopyasını da iptal et (işi yukarıdaki yapıyor). */
    @EventHandler(priority = EventPriority.HIGH)
    public void onInteractAt(PlayerInteractAtEntityEvent e) {
        if (npcs.idOf(e.getRightClicked()) != null) e.setCancelled(true);
    }

    /** NPC'ye vurup zarar vermeyi engelle. */
    @EventHandler(priority = EventPriority.HIGH)
    public void onDamage(EntityDamageEvent e) {
        if (npcs.idOf(e.getEntity()) != null) e.setCancelled(true);
    }

    @EventHandler
    public void onQuit(PlayerQuitEvent e) {
        cooldown.remove(e.getPlayer().getUniqueId());
    }
}

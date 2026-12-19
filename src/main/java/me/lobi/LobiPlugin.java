package me.lobi;

import me.lobi.npc.NpcCommands;
import me.lobi.npc.NpcListener;
import me.lobi.npc.NpcManager;
import org.bukkit.Bukkit;
import org.bukkit.ChatColor;
import org.bukkit.Location;
import org.bukkit.World;
import org.bukkit.command.Command;
import org.bukkit.command.CommandSender;
import org.bukkit.plugin.java.JavaPlugin;

public class LobiPlugin extends JavaPlugin {

    private AuthManager auth;
    private LobbyScoreboard scoreboard;
    private NpcManager npcs;

    @Override
    public void onEnable() {
        saveDefaultConfig();

        auth = new AuthManager(this);
        scoreboard = new LobbyScoreboard(this);
        npcs = new NpcManager(this);

        getServer().getPluginManager().registerEvents(new AuthListener(this, auth), this);
        getServer().getPluginManager().registerEvents(new LobbyListener(this, scoreboard), this);
        getServer().getPluginManager().registerEvents(new NpcListener(this, npcs), this);

        AuthCommands cmds = new AuthCommands(this, auth);
        getCommand("register").setExecutor(cmds);
        getCommand("login").setExecutor(cmds);

        NpcCommands nc = new NpcCommands(npcs);
        getCommand("lobinpc").setExecutor(nc);
        getCommand("lobinpc").setTabCompleter(nc);

        scoreboard.start();
        npcs.start();
        getLogger().info("LobiPlugin aktif.");
    }

    @Override
    public void onDisable() {
        if (npcs != null) npcs.stop();
        if (scoreboard != null) scoreboard.stop();
        if (auth != null) auth.save();
    }

    @Override
    public boolean onCommand(CommandSender sender, Command command, String label, String[] args) {
        if (command.getName().equalsIgnoreCase("lobi")) {
            if (args.length == 1 && args[0].equalsIgnoreCase("reload")) {
                reloadConfig();
                scoreboard.reload();
                npcs.reload();
                sender.sendMessage(ChatColor.GREEN + "Config yenilendi.");
            } else {
                sender.sendMessage(ChatColor.YELLOW + "Kullanım: /lobi reload");
            }
            return true;
        }
        return false;
    }

    /** Config'teki spawn noktası. Dünya yüklü değilse null döner. */
    public Location getLobbySpawn() {
        World w = Bukkit.getWorld(getConfig().getString("world", "lobi"));
        if (w == null) return null;
        return new Location(
                w,
                getConfig().getDouble("spawn.x"),
                getConfig().getDouble("spawn.y"),
                getConfig().getDouble("spawn.z"),
                (float) getConfig().getDouble("spawn.yaw"),
                (float) getConfig().getDouble("spawn.pitch"));
    }

    public AuthManager getAuth() { return auth; }
}

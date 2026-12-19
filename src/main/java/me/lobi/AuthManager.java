package me.lobi;

import org.bukkit.configuration.file.YamlConfiguration;

import javax.crypto.SecretKeyFactory;
import javax.crypto.spec.PBEKeySpec;
import java.io.File;
import java.io.IOException;
import java.security.MessageDigest;
import java.security.SecureRandom;
import java.util.Base64;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

public class AuthManager {

    private final LobiPlugin plugin;
    private final File file;
    private final YamlConfiguration data;
    private final Set<UUID> loggedIn = ConcurrentHashMap.newKeySet();

    public AuthManager(LobiPlugin plugin) {
        this.plugin = plugin;
        this.file = new File(plugin.getDataFolder(), "players.yml");
        this.data = YamlConfiguration.loadConfiguration(file);
    }

    public boolean isRegistered(UUID id) {
        return data.contains("players." + id + ".hash");
    }

    public boolean isLoggedIn(UUID id) { return loggedIn.contains(id); }

    public void setLoggedIn(UUID id, boolean state) {
        if (state) loggedIn.add(id); else loggedIn.remove(id);
    }

    public void register(UUID id, String name, String password) {
        byte[] salt = new byte[16];
        new SecureRandom().nextBytes(salt);
        data.set("players." + id + ".name", name);
        data.set("players." + id + ".salt", Base64.getEncoder().encodeToString(salt));
        data.set("players." + id + ".hash", hash(password, salt));
        save();
    }

    public boolean checkPassword(UUID id, String password) {
        String saltStr = data.getString("players." + id + ".salt");
        String hashStr = data.getString("players." + id + ".hash");
        if (saltStr == null || hashStr == null) return false;
        byte[] salt = Base64.getDecoder().decode(saltStr);
        return MessageDigest.isEqual(hash(password, salt).getBytes(), hashStr.getBytes());
    }

    private String hash(String password, byte[] salt) {
        try {
            PBEKeySpec spec = new PBEKeySpec(password.toCharArray(), salt, 65536, 256);
            byte[] h = SecretKeyFactory.getInstance("PBKDF2WithHmacSHA256").generateSecret(spec).getEncoded();
            return Base64.getEncoder().encodeToString(h);
        } catch (Exception e) {
            throw new IllegalStateException(e);
        }
    }

    public synchronized void save() {
        try {
            plugin.getDataFolder().mkdirs();
            data.save(file);
        } catch (IOException e) {
            plugin.getLogger().severe("players.yml kaydedilemedi: " + e.getMessage());
        }
    }
}

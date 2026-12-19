package me.lobi.npc;

import me.lobi.LobiPlugin;
import org.bukkit.Bukkit;
import org.bukkit.ChatColor;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.NamespacedKey;
import org.bukkit.Particle;
import org.bukkit.World;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.entity.BlockDisplay;
import org.bukkit.entity.Display;
import org.bukkit.entity.Entity;
import org.bukkit.entity.Interaction;
import org.bukkit.entity.Player;
import org.bukkit.entity.TextDisplay;
import org.bukkit.persistence.PersistentDataType;
import org.bukkit.scheduler.BukkitTask;
import org.bukkit.util.Transformation;
import org.joml.Quaternionf;
import org.joml.Vector3f;

import java.io.File;
import java.io.IOException;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * Bloklardan yapılmış animasyonlu NPC (BlockDisplay modeli).
 *
 * Model +Z yönüne bakar, ayakları y=0'dadır. Her parça bir "eklem" grubuna bağlıdır
 * (kafa, kollar, bacaklar). Her güncellemede grup dönüşleri hesaplanır ve client
 * tarafında yumuşak geçişle (interpolation) oynatılır.
 * Tıklama için görünmez bir Interaction entity kullanılır.
 */
public class NpcManager {

    // ------------------------------------------------------------ model tanımı

    private enum Group {
        STATIC(0f, 0f, 0f),
        HEAD(0f, 1.42f, 0f),
        ARM_R(-0.38f, 1.38f, 0f),   // karakterin sağı, +Z'ye bakınca -X tarafı
        ARM_L(0.38f, 1.38f, 0f),
        LEG_R(-0.13f, 0.72f, 0f),
        LEG_L(0.13f, 0.72f, 0f);

        final Vector3f pivot;

        Group(float x, float y, float z) {
            this.pivot = new Vector3f(x, y, z);
        }
    }

    private static class Part {
        final Group group;
        final Material mat;
        final Vector3f anchor;   // parçanın kendi dönme noktası (eklemden göre)
        final Vector3f min;      // kutunun köşesi (anchor'a göre, kendi dönüşünden önce)
        final Vector3f size;
        final Quaternionf local; // parçanın kendi eğimi (boynuz gibi)
        final boolean glow;

        BlockDisplay entity;
        Vector3f lastT;
        Quaternionf lastQ;

        Part(Group g, Material m, Vector3f anchor, Vector3f min, Vector3f size, Quaternionf local, boolean glow) {
            this.group = g;
            this.mat = m;
            this.anchor = anchor;
            this.min = min;
            this.size = size;
            this.local = local;
            this.glow = glow;
        }

        void apply(Quaternionf qy, Quaternionf qg, int duration) {
            Quaternionf left = new Quaternionf(qy).mul(qg).mul(local);

            Vector3f v = new Vector3f(min);
            local.transform(v);          // Ql * min
            v.add(anchor);               // + anchor
            qg.transform(v);             // Qg * (...)
            v.add(group.pivot);          // + pivot
            qy.transform(v);             // Qy * (...)

            if (lastT != null && lastT.equals(v, 1e-4f) && lastQ.equals(left, 1e-4f)) return;
            lastT = new Vector3f(v);
            lastQ = new Quaternionf(left);

            entity.setInterpolationDelay(0);
            entity.setInterpolationDuration(duration);
            entity.setTransformation(new Transformation(v, left, new Vector3f(size), new Quaternionf()));
        }
    }

    private static class Orb {
        final float phase;
        final float height;
        BlockDisplay entity;

        Orb(float phase, float height) {
            this.phase = phase;
            this.height = height;
        }
    }

    private static Vector3f v3(float x, float y, float z) {
        return new Vector3f(x, y, z);
    }

    private static Part box(Group g, Material m, float mx, float my, float mz, float sx, float sy, float sz) {
        return new Part(g, m, v3(0, 0, 0), v3(mx, my, mz), v3(sx, sy, sz), new Quaternionf(), false);
    }

    private static Part glowBox(Group g, Material m, float mx, float my, float mz, float sx, float sy, float sz) {
        return new Part(g, m, v3(0, 0, 0), v3(mx, my, mz), v3(sx, sy, sz), new Quaternionf(), true);
    }

    private static Part tilted(Group g, Material m, float ax, float ay, float az, float zDeg,
                               float mx, float my, float mz, float sx, float sy, float sz) {
        Quaternionf q = new Quaternionf().rotateZ((float) Math.toRadians(zDeg));
        return new Part(g, m, v3(ax, ay, az), v3(mx, my, mz), v3(sx, sy, sz), q, false);
    }

    /** Modelin tüm parçaları. */
    private static List<Part> blueprint() {
        List<Part> p = new ArrayList<>();

        // --- bacaklar + botlar
        for (Group g : new Group[]{Group.LEG_R, Group.LEG_L}) {
            p.add(box(g, Material.POLISHED_BLACKSTONE, -0.11f, -0.72f, -0.13f, 0.22f, 0.72f, 0.26f));
            p.add(box(g, Material.NETHERITE_BLOCK, -0.12f, -0.72f, -0.17f, 0.24f, 0.16f, 0.38f));
        }

        // --- gövde
        p.add(box(Group.STATIC, Material.NETHERITE_BLOCK, -0.27f, 0.72f, -0.15f, 0.54f, 0.70f, 0.30f));
        p.add(box(Group.STATIC, Material.RED_CONCRETE, -0.28f, 0.72f, -0.16f, 0.56f, 0.10f, 0.32f));   // kemer
        p.add(box(Group.STATIC, Material.RED_CONCRETE, -0.20f, 0.92f, 0.15f, 0.40f, 0.40f, 0.04f));    // göğüs zırhı
        p.add(glowBox(Group.STATIC, Material.GOLD_BLOCK, -0.07f, 1.05f, 0.19f, 0.14f, 0.14f, 0.03f)); // amblem

        // --- kollar (omuzluk + kol + el)
        for (Group g : new Group[]{Group.ARM_R, Group.ARM_L}) {
            p.add(box(g, Material.RED_CONCRETE, -0.15f, -0.04f, -0.15f, 0.30f, 0.12f, 0.30f));
            p.add(box(g, Material.POLISHED_BLACKSTONE, -0.10f, -0.60f, -0.10f, 0.20f, 0.60f, 0.20f));
            p.add(box(g, Material.NETHERITE_BLOCK, -0.11f, -0.72f, -0.11f, 0.22f, 0.14f, 0.22f));
        }

        // --- kılıç (sağ elde, kolla birlikte hareket eder)
        p.add(box(Group.ARM_R, Material.DARK_OAK_PLANKS, -0.035f, -0.685f, -0.12f, 0.07f, 0.07f, 0.20f));
        p.add(box(Group.ARM_R, Material.GOLD_BLOCK, -0.12f, -0.70f, 0.08f, 0.24f, 0.10f, 0.04f));
        p.add(box(Group.ARM_R, Material.DIAMOND_BLOCK, -0.025f, -0.69f, 0.12f, 0.05f, 0.08f, 0.80f));
        p.add(box(Group.ARM_R, Material.DIAMOND_BLOCK, -0.02f, -0.68f, 0.92f, 0.04f, 0.06f, 0.12f));

        // --- kafa
        p.add(box(Group.HEAD, Material.POLISHED_BLACKSTONE_BRICKS, -0.23f, 0f, -0.23f, 0.46f, 0.46f, 0.46f));
        p.add(glowBox(Group.HEAD, Material.REDSTONE_BLOCK, -0.16f, 0.22f, 0.23f, 0.11f, 0.06f, 0.03f)); // gözler
        p.add(glowBox(Group.HEAD, Material.REDSTONE_BLOCK, 0.05f, 0.22f, 0.23f, 0.11f, 0.06f, 0.03f));
        p.add(box(Group.HEAD, Material.BLACKSTONE, -0.12f, 0.08f, 0.23f, 0.24f, 0.05f, 0.02f));         // ağız
        p.add(tilted(Group.HEAD, Material.BONE_BLOCK, -0.15f, 0.46f, 0f, 25f,
                -0.04f, -0.02f, -0.04f, 0.08f, 0.24f, 0.08f));                                           // boynuzlar
        p.add(tilted(Group.HEAD, Material.BONE_BLOCK, 0.15f, 0.46f, 0f, -25f,
                -0.04f, -0.02f, -0.04f, 0.08f, 0.24f, 0.08f));
        return p;
    }

    // ------------------------------------------------------------ NPC verisi

    private static class Npc {
        final String id;
        final String world;
        final double x, y, z;
        final float yaw;
        float curYaw;

        Interaction hit;
        TextDisplay text;
        final List<Part> parts = new ArrayList<>();
        final List<Orb> orbs = new ArrayList<>();

        Npc(String id, String world, double x, double y, double z, float yaw) {
            this.id = id;
            this.world = world;
            this.x = x;
            this.y = y;
            this.z = z;
            this.yaw = yaw;
            this.curYaw = yaw;
        }
    }

    private final LobiPlugin plugin;
    private final NamespacedKey key;
    private final File file;
    private final YamlConfiguration data;
    private final Map<String, Npc> npcs = new LinkedHashMap<>();
    private BukkitTask task;
    private long tick = 0;

    public NpcManager(LobiPlugin plugin) {
        this.plugin = plugin;
        this.key = new NamespacedKey(plugin, "npc");
        this.file = new File(plugin.getDataFolder(), "npcs.yml");
        this.data = YamlConfiguration.loadConfiguration(file);

        ConfigurationSection s = data.getConfigurationSection("npcs");
        if (s != null) {
            for (String id : s.getKeys(false)) {
                ConfigurationSection c = s.getConfigurationSection(id);
                if (c == null) continue;
                npcs.put(id, new Npc(id, c.getString("world", "lobi"),
                        c.getDouble("x"), c.getDouble("y"), c.getDouble("z"),
                        (float) c.getDouble("yaw")));
            }
        }
    }

    // ------------------------------------------------------------ yaşam döngüsü

    public void start() {
        task = Bukkit.getScheduler().runTaskTimer(plugin, () -> {
            tick += 2;
            for (Npc n : new ArrayList<>(npcs.values())) tickNpc(n);
        }, 20L, 2L);
    }

    public void stop() {
        if (task != null) task.cancel();
        for (Npc n : npcs.values()) despawn(n);
    }

    /** Hepsini silip (config değişikliğiyle) yeniden doğurur. */
    public void reload() {
        for (Npc n : npcs.values()) despawn(n);
    }

    // ------------------------------------------------------------ ekle / sil

    public static boolean validId(String id) {
        return id.matches("[a-z0-9_-]{1,16}");
    }

    public boolean add(String id, Location l) {
        if (npcs.containsKey(id) || l.getWorld() == null) return false;
        Npc n = new Npc(id, l.getWorld().getName(), l.getX(), l.getY(), l.getZ(), l.getYaw());
        npcs.put(id, n);
        data.set("npcs." + id + ".world", n.world);
        data.set("npcs." + id + ".x", n.x);
        data.set("npcs." + id + ".y", n.y);
        data.set("npcs." + id + ".z", n.z);
        data.set("npcs." + id + ".yaw", (double) n.yaw);
        saveFile();
        tickNpc(n);
        return true;
    }

    public boolean remove(String id) {
        Npc n = npcs.remove(id);
        if (n == null) return false;
        despawn(n);
        data.set("npcs." + id, null);
        saveFile();
        return true;
    }

    public Set<String> ids() {
        return npcs.keySet();
    }

    /** Entity bir NPC'ye (model, hologram, tıklama kutusu) aitse id'sini döner. */
    public String idOf(Entity e) {
        return e.getPersistentDataContainer().get(key, PersistentDataType.STRING);
    }

    private void saveFile() {
        try {
            plugin.getDataFolder().mkdirs();
            data.save(file);
        } catch (IOException ex) {
            plugin.getLogger().severe("npcs.yml kaydedilemedi: " + ex.getMessage());
        }
    }

    // ------------------------------------------------------------ her tick'te

    private void tickNpc(Npc n) {
        World w = Bukkit.getWorld(n.world);
        if (w == null) return; // dünya (Multiverse) henüz yüklenmedi
        Location base = new Location(w, n.x, n.y, n.z, 0f, 0f);
        if (!w.isChunkLoaded(base.getBlockX() >> 4, base.getBlockZ() >> 4)) return;

        if (n.hit == null || !n.hit.isValid() || n.text == null || !n.text.isValid()) {
            despawn(n);
            spawn(n, base);
        }

        double range = plugin.getConfig().getDouble("npc.animate-range", 32.0);
        boolean anyNear = false;
        for (Player p : w.getPlayers()) {
            if (p.getLocation().distanceSquared(base) < range * range) {
                anyNear = true;
                break;
            }
        }
        if (!anyNear) return;

        animate(n, w, base);
        if (tick % 20 == 0) n.text.setText(hologramText());
    }

    // ------------------------------------------------------------ animasyon

    private static float wrap(float a) {
        while (a > 180) a -= 360;
        while (a < -180) a += 360;
        return a;
    }

    private static float clamp(float v, float lo, float hi) {
        return Math.max(lo, Math.min(hi, v));
    }

    private void animate(Npc n, World w, Location base) {
        double t = tick / 20.0;
        double lookRange = plugin.getConfig().getDouble("npc.look-range", 8.0);

        Player nearest = null;
        double best = Double.MAX_VALUE;
        for (Player p : w.getPlayers()) {
            double d = p.getLocation().distanceSquared(base);
            if (d < best) {
                best = d;
                nearest = p;
            }
        }
        boolean near = nearest != null && best <= lookRange * lookRange;
        boolean close = nearest != null && best <= 5 * 5;

        // gövde yönü: oyuncuya doğru yumuşakça dön, yoksa ilk yönüne dön
        float targetYaw = n.yaw;
        float headPitch = 0f;
        if (near) {
            double dx = nearest.getLocation().getX() - n.x;
            double dz = nearest.getLocation().getZ() - n.z;
            targetYaw = (float) Math.toDegrees(Math.atan2(-dx, dz));

            double dy = nearest.getEyeLocation().getY() - (n.y + 1.65);
            double hd = Math.sqrt(dx * dx + dz * dz);
            headPitch = clamp((float) -Math.toDegrees(Math.atan2(dy, Math.max(hd, 0.01))), -35f, 35f);
        }
        float diff = wrap(targetYaw - n.curYaw);
        n.curYaw = n.curYaw + clamp(diff, -12f, 12f);
        float headRel = near ? clamp(wrap(targetYaw - n.curYaw), -70f, 70f) : 0f;

        Quaternionf qy = new Quaternionf().rotateY((float) -Math.toRadians(n.curYaw));

        // --- eklem dönüşleri
        Quaternionf qStatic = new Quaternionf();

        Quaternionf qHead = new Quaternionf()
                .rotateY((float) -Math.toRadians(headRel))
                .rotateX((float) Math.toRadians(headPitch + 2 * Math.sin(t * 1.6)));

        double aR, splayR, aL, splayL;
        if (close) {
            // selam: kılıçlı kol yukarıda sallanır
            aR = 150 + 12 * Math.sin(t * 8);
            splayR = 10 + 18 * Math.sin(t * 8);
            aL = 12 + 4 * Math.sin(t * 2 + 1);
            splayL = 8;
        } else {
            aR = 45 + 3 * Math.sin(t * 2);
            splayR = 6;
            aL = 8 + 4 * Math.sin(t * 2 + 1);
            splayL = 6 + 2 * Math.sin(t * 2);
        }
        Quaternionf qArmR = new Quaternionf()
                .rotateX((float) -Math.toRadians(aR))
                .rotateZ((float) -Math.toRadians(splayR));
        Quaternionf qArmL = new Quaternionf()
                .rotateX((float) -Math.toRadians(aL))
                .rotateZ((float) Math.toRadians(splayL));

        Quaternionf qLegR = new Quaternionf().rotateZ((float) -Math.toRadians(3));
        Quaternionf qLegL = new Quaternionf().rotateZ((float) Math.toRadians(3));

        for (Part part : n.parts) {
            Quaternionf qg = switch (part.group) {
                case STATIC -> qStatic;
                case HEAD -> qHead;
                case ARM_R -> qArmR;
                case ARM_L -> qArmL;
                case LEG_R -> qLegR;
                case LEG_L -> qLegL;
            };
            part.apply(qy, qg, 3);
        }

        // --- etrafında dönen kırmızı küreler
        for (Orb o : n.orbs) {
            double ang = t * 2.2 + o.phase;
            double r = 0.85;
            double cy = o.height + 0.08 * Math.sin(t * 2 + o.phase);
            Vector3f center = new Vector3f((float) (Math.cos(ang) * r), (float) cy, (float) (Math.sin(ang) * r));

            Quaternionf spin = new Quaternionf().rotateXYZ((float) (t * 2 + o.phase), (float) (t * 3), 0f);
            Vector3f half = new Vector3f(0.08f, 0.08f, 0.08f);
            spin.transform(half);
            center.sub(half);

            o.entity.setInterpolationDelay(0);
            o.entity.setInterpolationDuration(3);
            o.entity.setTransformation(new Transformation(center, spin, new Vector3f(0.16f, 0.16f, 0.16f), new Quaternionf()));
        }

        // --- partiküller
        if (tick % 10 == 0) {
            w.spawnParticle(Particle.PORTAL, base.clone().add(0, 1.0, 0), 8, 0.5, 0.9, 0.5, 0.25);
        }
        if (tick % 20 == 0) {
            w.spawnParticle(Particle.SOUL_FIRE_FLAME, base.clone().add(0, 0.1, 0), 3, 0.35, 0.05, 0.35, 0.01);
        }
    }

    // ------------------------------------------------------------ spawn / despawn

    private String hologramText() {
        String tw = plugin.getConfig().getString("npc.target-world", "pvp");
        World target = Bukkit.getWorld(tw);
        int pvp = target == null ? 0 : target.getPlayers().size();

        List<String> lines = new ArrayList<>();
        for (String line : plugin.getConfig().getStringList("npc.hologram")) {
            lines.add(ChatColor.translateAlternateColorCodes('&',
                    line.replace("%pvp_online%", String.valueOf(pvp))
                        .replace("%total%", String.valueOf(Bukkit.getOnlinePlayers().size()))));
        }
        return String.join("\n", lines);
    }

    private void spawn(Npc n, Location base) {
        World w = base.getWorld();

        // tıklama kutusu
        n.hit = w.spawn(base, Interaction.class, i -> {
            i.setInteractionWidth(0.9f);
            i.setInteractionHeight(2.15f);
            i.setResponsive(true);
            i.setPersistent(false);
            i.getPersistentDataContainer().set(key, PersistentDataType.STRING, n.id);
        });

        // model parçaları
        Quaternionf qy = new Quaternionf().rotateY((float) -Math.toRadians(n.curYaw));
        for (Part part : blueprint()) {
            part.entity = w.spawn(base, BlockDisplay.class, d -> {
                d.setBlock(part.mat.createBlockData());
                d.setPersistent(false);
                d.setInvulnerable(true);
                if (part.glow) d.setBrightness(new Display.Brightness(15, 15));
                d.getPersistentDataContainer().set(key, PersistentDataType.STRING, n.id);
            });
            part.apply(qy, new Quaternionf(), 0);
            n.parts.add(part);
        }

        // dönen küreler
        if (plugin.getConfig().getBoolean("npc.orbs", true)) {
            for (int i = 0; i < 3; i++) {
                Orb o = new Orb((float) (i * 2 * Math.PI / 3), 0.9f + 0.35f * i);
                o.entity = w.spawn(base, BlockDisplay.class, d -> {
                    d.setBlock(Material.REDSTONE_BLOCK.createBlockData());
                    d.setPersistent(false);
                    d.setInvulnerable(true);
                    d.setBrightness(new Display.Brightness(15, 15));
                    d.getPersistentDataContainer().set(key, PersistentDataType.STRING, n.id);
                });
                n.orbs.add(o);
            }
        }

        // hologram
        double height = plugin.getConfig().getDouble("npc.hologram-height", 2.75);
        Location tl = base.clone().add(0, height, 0);
        n.text = w.spawn(tl, TextDisplay.class, t -> {
            t.setBillboard(Display.Billboard.CENTER);
            t.setShadowed(true);
            t.setPersistent(false);
            t.setInvulnerable(true);
            t.setText(hologramText());
            t.getPersistentDataContainer().set(key, PersistentDataType.STRING, n.id);
        });
    }

    private void despawn(Npc n) {
        if (n.hit != null) {
            n.hit.remove();
            n.hit = null;
        }
        if (n.text != null) {
            n.text.remove();
            n.text = null;
        }
        for (Part p : n.parts) {
            if (p.entity != null) p.entity.remove();
            p.entity = null;
        }
        n.parts.clear();
        for (Orb o : n.orbs) {
            if (o.entity != null) o.entity.remove();
        }
        n.orbs.clear();
    }
}

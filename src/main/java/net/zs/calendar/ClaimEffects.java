package net.zs.calendar;

import org.bukkit.Bukkit;
import org.bukkit.Color;
import org.bukkit.FireworkEffect;
import org.bukkit.Location;
import org.bukkit.Particle;
import org.bukkit.World;
import org.bukkit.configuration.file.FileConfiguration;
import org.bukkit.entity.Firework;
import org.bukkit.entity.Player;
import org.bukkit.inventory.meta.FireworkMeta;
import org.bukkit.metadata.FixedMetadataValue;
import org.bukkit.scheduler.BukkitRunnable;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.ThreadLocalRandom;

public final class ClaimEffects {

    /** Metadata para identificar los cohetes del plugin (y cancelarles el daño). */
    public static final String META = "zscalendar_fw";

    private ClaimEffects() {
    }

    public static void play(ZSCalendar plugin, Player p, int day) {
        FileConfiguration c = plugin.getConfig();
        if (!c.getBoolean("effects.enabled", true)) return;

        playSounds(plugin, p, c.getStringList("effects.sounds"));

        if (c.getBoolean("effects.particles.enabled", true)) {
            burst(plugin, p);
            helix(plugin, p);
        }
        if (c.getBoolean("effects.fireworks.enabled", true)) {
            fireworks(plugin, p, day);
        }
    }

    // ---------- Sonidos ----------
    // Formato: "sonido;volumen;tono;delay_en_ticks"

    private static void playSounds(ZSCalendar plugin, Player p, List<String> list) {
        for (String line : list) {
            String[] a = line.split(";");
            final String name = a[0].trim();
            final float vol = a.length > 1 ? parseFloat(a[1], 1f) : 1f;
            final float pitch = a.length > 2 ? parseFloat(a[2], 1f) : 1f;
            long delay = a.length > 3 ? (long) parseFloat(a[3], 0f) : 0L;

            Runnable r = () -> {
                if (!p.isOnline()) return;
                try {
                    p.playSound(p.getLocation(), name, vol, pitch);
                } catch (Exception ignored) {
                }
            };
            if (delay <= 0) r.run();
            else Bukkit.getScheduler().runTaskLater(plugin, r, delay);
        }
    }

    private static float parseFloat(String s, float def) {
        try {
            return Float.parseFloat(s.trim());
        } catch (Exception e) {
            return def;
        }
    }

    // ---------- Cohetes ----------

    private static void fireworks(ZSCalendar plugin, Player p, int day) {
        FileConfiguration c = plugin.getConfig();
        int amount = c.getInt("effects.fireworks.amount", 3);
        if (day == 24) amount += c.getInt("effects.fireworks.day24-extra", 3);
        long delay = Math.max(1, c.getInt("effects.fireworks.delay-ticks", 6));

        for (int i = 0; i < amount; i++) {
            Bukkit.getScheduler().runTaskLater(plugin, () -> {
                if (p.isOnline()) launch(plugin, p);
            }, i * delay);
        }
    }

    private static void launch(ZSCalendar plugin, Player p) {
        FileConfiguration c = plugin.getConfig();
        double radius = c.getDouble("effects.fireworks.radius", 2.0);
        double height = c.getDouble("effects.fireworks.height", 1.5);

        Location loc = p.getLocation().add(rnd(radius), height, rnd(radius));
        World w = loc.getWorld();
        if (w == null) return;

        Firework fw = w.spawn(loc, Firework.class);
        FireworkMeta meta = fw.getFireworkMeta();
        meta.addEffect(buildEffect(c));
        meta.setPower(0);
        fw.setFireworkMeta(meta);
        fw.setMetadata(META, new FixedMetadataValue(plugin, true));
        fw.detonate();
    }

    private static FireworkEffect buildEffect(FileConfiguration c) {
        List<Color> colors = new ArrayList<>();
        for (String s : c.getStringList("effects.fireworks.colors")) {
            Color col = parseColor(s);
            if (col != null) colors.add(col);
        }
        if (colors.isEmpty()) {
            colors.add(Color.RED);
            colors.add(Color.GREEN);
            colors.add(Color.WHITE);
        }

        List<String> types = c.getStringList("effects.fireworks.types");
        FireworkEffect.Type type = FireworkEffect.Type.BALL_LARGE;
        if (!types.isEmpty()) {
            try {
                type = FireworkEffect.Type.valueOf(
                        types.get(ThreadLocalRandom.current().nextInt(types.size())).trim().toUpperCase());
            } catch (Exception ignored) {
            }
        }

        ThreadLocalRandom r = ThreadLocalRandom.current();
        FireworkEffect.Builder b = FireworkEffect.builder()
                .with(type)
                .withColor(colors.get(r.nextInt(colors.size())), colors.get(r.nextInt(colors.size())))
                .withFade(colors.get(r.nextInt(colors.size())))
                .flicker(c.getBoolean("effects.fireworks.flicker", true))
                .trail(c.getBoolean("effects.fireworks.trail", true));
        return b.build();
    }

    private static Color parseColor(String s) {
        try {
            String hex = s.trim();
            if (hex.startsWith("#")) hex = hex.substring(1);
            return Color.fromRGB(Integer.parseInt(hex, 16));
        } catch (Exception e) {
            return null;
        }
    }

    // ---------- Partículas ----------

    /** Explosión de partículas alrededor del jugador. */
    private static void burst(ZSCalendar plugin, Player p) {
        FileConfiguration c = plugin.getConfig();
        int count = c.getInt("effects.particles.burst-count", 25);
        Location loc = p.getLocation().add(0, 1, 0);
        World w = loc.getWorld();
        if (w == null) return;

        for (String name : c.getStringList("effects.particles.burst")) {
            Particle part = resolve(name);
            if (part == null) continue;
            w.spawnParticle(part, loc, count, 0.6, 0.8, 0.6, 0.15);
        }
    }

    /** Hélice que sube alrededor del jugador. */
    private static void helix(ZSCalendar plugin, Player p) {
        FileConfiguration c = plugin.getConfig();
        final int duration = Math.max(5, c.getInt("effects.particles.helix-duration-ticks", 30));
        final double radius = c.getDouble("effects.particles.helix-radius", 0.9);
        final double height = c.getDouble("effects.particles.helix-height", 2.2);

        final List<Particle> parts = new ArrayList<>();
        for (String name : c.getStringList("effects.particles.helix")) {
            Particle part = resolve(name);
            if (part != null) parts.add(part);
        }
        if (parts.isEmpty()) return;

        new BukkitRunnable() {
            int t = 0;

            @Override
            public void run() {
                if (!p.isOnline() || t >= duration) {
                    cancel();
                    return;
                }
                Location base = p.getLocation();
                World w = base.getWorld();
                if (w == null) {
                    cancel();
                    return;
                }
                for (int s = 0; s < 2; s++) {
                    double step = t + s * 0.5;
                    double y = (step / duration) * height;
                    for (int k = 0; k < parts.size(); k++) {
                        double a = step * 0.6 + k * (2 * Math.PI / parts.size());
                        Location loc = base.clone().add(Math.cos(a) * radius, y, Math.sin(a) * radius);
                        w.spawnParticle(parts.get(k), loc, 1, 0, 0, 0, 0);
                    }
                }
                t++;
            }
        }.runTaskTimer(plugin, 0L, 1L);
    }

    /**
     * Acepta varios nombres separados por coma como respaldo entre versiones,
     * ej: "FIREWORKS_SPARK,FIREWORK". Usa el primero que exista.
     */
    private static Particle resolve(String names) {
        for (String n : names.split(",")) {
            try {
                Particle part = Particle.valueOf(n.trim().toUpperCase());
                if (part.getDataType() == Void.class) return part;
            } catch (Exception ignored) {
            }
        }
        return null;
    }

    private static double rnd(double r) {
        if (r <= 0) return 0;
        return ThreadLocalRandom.current().nextDouble(-r, r);
    }
                                      }

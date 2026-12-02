package net.zs.calendar;

import org.bukkit.Bukkit;
import org.bukkit.configuration.file.FileConfiguration;
import org.bukkit.entity.Player;

import java.util.ArrayList;
import java.util.List;

public final class ClaimMessages {

    private ClaimMessages() {
    }

    /** Envía título, mensajes de chat y anuncio global al reclamar un regalo. */
    public static void send(ZSCalendar plugin, Player p, int day) {
        FileConfiguration c = plugin.getConfig();

        // ----- Título -----
        if (c.getBoolean("claim.title-enabled", true)) {
            String title = str(c, day, "title", "&a&l¡REGALO ABIERTO!");
            String subtitle = str(c, day, "subtitle", "&7Día &f{day}");
            int fadeIn = c.getInt("claim.title-fade-in", 10);
            int stay = c.getInt("claim.title-stay", 50);
            int fadeOut = c.getInt("claim.title-fade-out", 20);
            p.sendTitle(Colors.c(fmt(plugin, p, day, title)),
                    Colors.c(fmt(plugin, p, day, subtitle)),
                    fadeIn, stay, fadeOut);
        }

        // ----- Mensajes en el chat del jugador -----
        for (String line : list(c, day, "messages")) {
            p.sendMessage(Colors.c(fmt(plugin, p, day, line)));
        }

        // ----- Anuncio global (opcional) -----
        for (String line : list(c, day, "broadcast")) {
            Bukkit.broadcastMessage(Colors.c(fmt(plugin, p, day, line)));
        }
    }

    // ---------- Helpers ----------

    /** Busca claim.days.<día>.<key>; si no existe usa claim.<key>. */
    private static String str(FileConfiguration c, int day, String key, String def) {
        String path = "claim.days." + day + "." + key;
        if (c.isSet(path)) return c.getString(path, def);
        return c.getString("claim." + key, def);
    }

    private static List<String> list(FileConfiguration c, int day, String key) {
        String path = "claim.days." + day + "." + key;
        if (c.isSet(path)) return new ArrayList<>(c.getStringList(path));
        return new ArrayList<>(c.getStringList("claim." + key));
    }

    private static String fmt(ZSCalendar plugin, Player p, int day, String s) {
        return s.replace("{day}", String.valueOf(day))
                .replace("{date}", plugin.getManager().formatDate(day))
                .replace("{player}", p.getName())
                .replace("{server}", plugin.getConfig().getString("server-name", "Servidor"));
    }
}

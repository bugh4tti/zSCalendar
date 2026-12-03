package net.zs.calendar;

import org.bukkit.Bukkit;
import org.bukkit.command.PluginCommand;
import org.bukkit.entity.Player;
import org.bukkit.plugin.java.JavaPlugin;

import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

public class ZSCalendar extends JavaPlugin {

    private CalendarManager manager;

    /** Jugadores que están escribiendo un comando en el chat (UUID -> día). */
    private final Map<UUID, Integer> prompts = new ConcurrentHashMap<>();

    @Override
    public void onEnable() {
        saveDefaultConfig();
        ensureDefaults();
        manager = new CalendarManager(this);

        // Jugadores que ya están conectados (por ejemplo después de un /reload)
        for (Player p : Bukkit.getOnlinePlayers()) {
            manager.startSession(p.getUniqueId());
        }
        // Guarda el tiempo jugado cada 5 minutos por si el servidor se cae
        Bukkit.getScheduler().runTaskTimer(this, () -> manager.flushSessions(), 6000L, 6000L);

        PluginCommand cmd = getCommand("zscalendar");
        if (cmd != null) {
            CalendarCommand executor = new CalendarCommand(this);
            cmd.setExecutor(executor);
            cmd.setTabCompleter(executor);
        }

        getServer().getPluginManager().registerEvents(new MenuListener(this), this);
        getLogger().info("zSCalendar activado.");
    }

    @Override
    public void onDisable() {
        if (manager != null) manager.flushSessions();
    }

    public CalendarManager getManager() {
        return manager;
    }

    public Map<UUID, Integer> getPrompts() {
        return prompts;
    }

    /** Completa en el config.yml del servidor las claves que falten (usa el config del .jar). */
    public void ensureDefaults() {
        getConfig().options().copyDefaults(true);
        saveConfig();
    }

    public void reloadAll() {
        manager.flushSessions();
        reloadConfig();
        ensureDefaults();
        manager.load();
    }

    private String text(String key) {
        // getString con un solo argumento usa también los valores por defecto del .jar
        String s = getConfig().getString("messages." + key);
        return s == null ? "&cMensaje faltante: " + key : s;
    }

    /** Mensaje de config con prefijo. Pares de reemplazo: "{day}", "3", ... */
    public String msg(String key, String... pairs) {
        String s = text(key);
        for (int i = 0; i + 1 < pairs.length; i += 2) {
            s = s.replace(pairs[i], pairs[i + 1]);
        }
        String prefix = getConfig().getString("messages.prefix");
        return Colors.c((prefix == null ? "" : prefix) + s);
    }

    /** Mensaje sin prefijo (para listas y mensajes sueltos). */
    public String raw(String key, String... pairs) {
        String s = text(key);
        for (int i = 0; i + 1 < pairs.length; i += 2) {
            s = s.replace(pairs[i], pairs[i + 1]);
        }
        return Colors.c(s);
    }
}

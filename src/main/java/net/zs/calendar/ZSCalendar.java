package net.zs.calendar;

import org.bukkit.command.PluginCommand;
import org.bukkit.plugin.java.JavaPlugin;

public class ZSCalendar extends JavaPlugin {

    private CalendarManager manager;

    @Override
    public void onEnable() {
        saveDefaultConfig();
        manager = new CalendarManager(this);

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
        if (manager != null) manager.saveData();
    }

    public CalendarManager getManager() {
        return manager;
    }

    public void reloadAll() {
        reloadConfig();
        manager.load();
    }

    /** Mensaje de config con prefijo. Pares de reemplazo: "{day}", "3", ... */
    public String msg(String key, String... pairs) {
        String s = getConfig().getString("messages." + key, "&cMensaje faltante: " + key);
        for (int i = 0; i + 1 < pairs.length; i += 2) {
            s = s.replace(pairs[i], pairs[i + 1]);
        }
        return Colors.c(getConfig().getString("messages.prefix", "") + s);
    }

    /** Mensaje sin prefijo (para listas). */
    public String raw(String key, String... pairs) {
        String s = getConfig().getString("messages." + key, "");
        for (int i = 0; i + 1 < pairs.length; i += 2) {
            s = s.replace(pairs[i], pairs[i + 1]);
        }
        return Colors.c(s);
    }
}

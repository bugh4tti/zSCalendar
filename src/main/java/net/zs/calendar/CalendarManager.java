package net.zs.calendar;

import org.bukkit.Bukkit;
import org.bukkit.configuration.file.FileConfiguration;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;

import java.io.File;
import java.io.IOException;
import java.time.Duration;
import java.time.ZoneId;
import java.time.ZonedDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.UUID;

public class CalendarManager {

    public enum Status {
        LOCKED, AVAILABLE, CLAIMED, EXPIRED
    }

    private final ZSCalendar plugin;
    private File dataFile;
    private FileConfiguration data;

    private ZoneId zone;
    private int year;
    private boolean day1Always;
    private boolean allowMissed;
    private final int[] slots = new int[24];

    public CalendarManager(ZSCalendar plugin) {
        this.plugin = plugin;
        load();
    }

    public void load() {
        FileConfiguration c = plugin.getConfig();
        try {
            zone = ZoneId.of(c.getString("event.timezone", "America/Argentina/Cordoba"));
        } catch (Exception e) {
            zone = ZoneId.systemDefault();
        }
        year = c.getInt("event.year", 2026);
        day1Always = c.getBoolean("event.day1-always-available", true);
        allowMissed = c.getBoolean("event.allow-claim-missed-days", true);

        List<Integer> list = c.getIntegerList("menu.slots");
        int[] def = {49, 37, 38, 39, 40, 41, 42, 43, 28, 29, 30, 31, 32, 33, 34, 20, 21, 22, 23, 24, 12, 13, 14, 4};
        for (int i = 0; i < 24; i++) {
            slots[i] = (list.size() == 24) ? list.get(i) : def[i];
        }

        dataFile = new File(plugin.getDataFolder(), "data.yml");
        data = YamlConfiguration.loadConfiguration(dataFile);
    }

    // ---------- Slots ----------

    public int getSlot(int day) {
        return slots[day - 1];
    }

    public int dayAtSlot(int slot) {
        for (int i = 0; i < 24; i++) {
            if (slots[i] == slot) return i + 1;
        }
        return -1;
    }

    // ---------- Fechas ----------

    public ZonedDateTime now() {
        return ZonedDateTime.now(zone);
    }

    public Status getStatus(UUID id, int day) {
        if (isClaimed(id, day)) return Status.CLAIMED;
        if (day == 1 && day1Always) return Status.AVAILABLE;

        ZonedDateTime n = now();
        if (n.getYear() < year || (n.getYear() == year && n.getMonthValue() < 12)) {
            return Status.LOCKED;
        }
        if (n.getYear() > year) {
            return allowMissed ? Status.AVAILABLE : Status.EXPIRED;
        }
        int today = n.getDayOfMonth();
        if (day > today) return Status.LOCKED;
        if (day < today && !allowMissed) return Status.EXPIRED;
        return Status.AVAILABLE;
    }

    public Duration untilUnlock(int day) {
        ZonedDateTime target = ZonedDateTime.of(year, 12, day, 0, 0, 0, 0, zone);
        return Duration.between(now(), target);
    }

    public String formatDuration(Duration d) {
        long s = Math.max(0, d.getSeconds());
        long days = s / 86400;
        long h = (s % 86400) / 3600;
        long m = (s % 3600) / 60;
        long sec = s % 60;
        if (days > 0) return String.format("%dd %02d:%02d:%02d", days, h, m, sec);
        return String.format("%02d:%02d:%02d", h, m, sec);
    }

    public String formatDate(int day) {
        return plugin.getConfig().getString("event.date-format", "{day} de diciembre")
                .replace("{day}", String.valueOf(day));
    }

    // ---------- Datos de jugadores ----------

    private String path(UUID id) {
        return "players." + id + "." + year;
    }

    public boolean isClaimed(UUID id, int day) {
        return data.getIntegerList(path(id)).contains(day);
    }

    public void setClaimed(UUID id, int day) {
        List<Integer> list = new ArrayList<>(data.getIntegerList(path(id)));
        if (!list.contains(day)) list.add(day);
        data.set(path(id), list);
        saveData();
    }

    public void resetDay(UUID id, int day) {
        List<Integer> list = new ArrayList<>(data.getIntegerList(path(id)));
        list.remove(Integer.valueOf(day));
        data.set(path(id), list);
        saveData();
    }

    public void resetAll(UUID id) {
        data.set(path(id), null);
        saveData();
    }

    public void saveData() {
        try {
            data.save(dataFile);
        } catch (IOException e) {
            plugin.getLogger().warning("No se pudo guardar data.yml: " + e.getMessage());
        }
    }

    // ---------- Recompensas ----------

    public List<ItemStack> getItems(int day) {
        List<ItemStack> out = new ArrayList<>();
        List<?> raw = plugin.getConfig().getList("rewards." + day + ".items");
        if (raw == null) return out;
        for (Object o : raw) {
            if (o instanceof ItemStack) out.add((ItemStack) o);
        }
        return out;
    }

    public void setItems(int day, List<ItemStack> items) {
        plugin.getConfig().set("rewards." + day + ".items", items);
        plugin.saveConfig();
    }

    public List<String> getCommands(int day) {
        return new ArrayList<>(plugin.getConfig().getStringList("rewards." + day + ".commands"));
    }

    public void setCommands(int day, List<String> cmds) {
        plugin.getConfig().set("rewards." + day + ".commands", cmds);
        plugin.saveConfig();
    }

    /** Marca el día como reclamado y entrega la recompensa. */
    public void claim(Player p, int day) {
        setClaimed(p.getUniqueId(), day);

        for (ItemStack it : getItems(day)) {
            Map<Integer, ItemStack> left = p.getInventory().addItem(it.clone());
            for (ItemStack l : left.values()) {
                p.getWorld().dropItemNaturally(p.getLocation(), l);
            }
        }

        for (String cmd : getCommands(day)) {
            String run = cmd.startsWith("/") ? cmd.substring(1) : cmd;
            run = run.replace("{player}", p.getName()).replace("{day}", String.valueOf(day));
            Bukkit.dispatchCommand(Bukkit.getConsoleSender(), run);
        }
    }
}

package net.zs.calendar;

import org.bukkit.Bukkit;
import org.bukkit.Material;
import org.bukkit.configuration.file.FileConfiguration;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;
import org.bukkit.inventory.meta.SkullMeta;
import org.bukkit.profile.PlayerProfile;

import java.io.File;
import java.io.IOException;
import java.net.URL;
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

    public enum IconResult {
        HEAD, MATERIAL, NO_TEXTURE, INVALID
    }

    /** Estados que tienen ícono propio. */
    public static final String[] STATES = {"locked", "available", "claimed", "expired", "special"};

    /** Máximo de ítems por día (los slots que tiene el editor). */
    public static final int MAX_ITEMS = 21;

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

    /** Agrega un ítem como recompensa. Devuelve false si el día ya está lleno. */
    public boolean addItem(int day, ItemStack item) {
        List<ItemStack> list = getItems(day);
        if (list.size() >= MAX_ITEMS) return false;
        list.add(item.clone());
        setItems(day, list);
        return true;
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

    // ---------- Iconos ----------

    public static boolean isState(String s) {
        for (String st : STATES) {
            if (st.equalsIgnoreCase(s)) return true;
        }
        return false;
    }

    public static String defaultMaterial(String state) {
        switch (state) {
            case "locked":
                return "RED_WOOL";
            case "available":
                return "LIME_WOOL";
            case "claimed":
                return "GRAY_WOOL";
            case "expired":
                return "BLACK_WOOL";
            default:
                return "BLUE_WOOL";
        }
    }

    /** Devuelve la URL de la skin de una cabeza personalizada, o null si no tiene. */
    public static String textureOf(ItemStack item) {
        if (item == null || item.getType() != Material.PLAYER_HEAD) return null;
        ItemMeta meta = item.getItemMeta();
        if (!(meta instanceof SkullMeta)) return null;
        try {
            PlayerProfile profile = ((SkullMeta) meta).getOwnerProfile();
            if (profile == null) return null;
            URL skin = profile.getTextures().getSkin();
            return skin == null ? null : skin.toString();
        } catch (Exception e) {
            return null;
        }
    }

    /**
     * Cambia el ícono de un estado usando el ítem de la mano.
     * day = 0 → global (todos los días). day 1-24 → solo ese día.
     */
    public IconResult setIcon(int day, String state, ItemStack hand) {
        if (hand == null || hand.getType() == Material.AIR) return IconResult.INVALID;

        String base = (day == 0) ? "items." + state : "rewards." + day + ".icons." + state;
        FileConfiguration c = plugin.getConfig();

        if (hand.getType() == Material.PLAYER_HEAD) {
            String tex = textureOf(hand);
            if (tex == null) return IconResult.NO_TEXTURE;
            c.set(base + ".material", "PLAYER_HEAD");
            c.set(base + ".texture", tex);
            plugin.saveConfig();
            return IconResult.HEAD;
        }

        c.set(base + ".material", hand.getType().name());
        c.set(base + ".texture", "");
        plugin.saveConfig();
        return IconResult.MATERIAL;
    }

    /** Restablece un ícono. Global → vuelve al material por defecto; día → quita el override. */
    public void clearIcon(int day, String state) {
        FileConfiguration c = plugin.getConfig();
        if (day == 0) {
            c.set("items." + state + ".material", defaultMaterial(state));
            c.set("items." + state + ".texture", "");
        } else {
            c.set("rewards." + day + ".icons." + state, null);
        }
        plugin.saveConfig();
    }
    }

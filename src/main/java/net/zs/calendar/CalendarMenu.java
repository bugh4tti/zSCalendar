package net.zs.calendar;

import org.bukkit.Bukkit;
import org.bukkit.Material;
import org.bukkit.NamespacedKey;
import org.bukkit.enchantments.Enchantment;
import org.bukkit.entity.Player;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.configuration.file.FileConfiguration;
import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.InventoryHolder;
import org.bukkit.inventory.ItemFlag;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;
import org.bukkit.inventory.meta.SkullMeta;
import org.bukkit.profile.PlayerProfile;

import java.net.URL;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Base64;
import java.util.List;
import java.util.UUID;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

public class CalendarMenu {

    // ---------- Holders ----------

    public static class CalendarHolder implements InventoryHolder {
        private final boolean edit;
        private Inventory inventory;

        public CalendarHolder(boolean edit) {
            this.edit = edit;
        }

        public boolean isEdit() {
            return edit;
        }

        public void setInventory(Inventory inventory) {
            this.inventory = inventory;
        }

        @Override
        public Inventory getInventory() {
            return inventory;
        }
    }

    public static class RewardHolder implements InventoryHolder {
        private final int day;
        private Inventory inventory;

        public RewardHolder(int day) {
            this.day = day;
        }

        public int getDay() {
            return day;
        }

        public void setInventory(Inventory inventory) {
            this.inventory = inventory;
        }

        @Override
        public Inventory getInventory() {
            return inventory;
        }
    }

    // ---------- Abrir menús ----------

    public static void open(ZSCalendar plugin, Player p, boolean edit) {
        FileConfiguration c = plugin.getConfig();
        CalendarHolder holder = new CalendarHolder(edit);
        String title = Colors.c(c.getString(edit ? "menu.edit-title" : "menu.title",
                edit ? "&8Editor · Calendario de Adviento" : "&8Calendario de Adviento"));
        Inventory inv = Bukkit.createInventory(holder, 54, title);
        holder.setInventory(inv);
        fill(plugin, inv, p, edit);
        p.openInventory(inv);
    }

    public static void openRewards(ZSCalendar plugin, Player p, int day) {
        RewardHolder holder = new RewardHolder(day);
        String title = Colors.c(plugin.getConfig().getString("menu.rewards-title", "&8Recompensas · Día {day}")
                .replace("{day}", String.valueOf(day)));
        Inventory inv = Bukkit.createInventory(holder, 27, title);
        holder.setInventory(inv);

        List<ItemStack> items = plugin.getManager().getItems(day);
        for (int i = 0; i < items.size() && i < 27; i++) {
            inv.setItem(i, items.get(i).clone());
        }
        p.openInventory(inv);
    }

    // ---------- Rellenar ----------

    public static void fill(ZSCalendar plugin, Inventory inv, Player p, boolean edit) {
        CalendarManager m = plugin.getManager();
        inv.clear();
        for (int day = 1; day <= 24; day++) {
            int slot = m.getSlot(day);
            if (slot < 0 || slot >= inv.getSize()) continue;
            inv.setItem(slot, edit ? buildEditItem(plugin, day) : buildItem(plugin, p, day));
        }
    }

    // ---------- Items ----------

    private static ItemStack buildItem(ZSCalendar plugin, Player p, int day) {
        FileConfiguration c = plugin.getConfig();
        CalendarManager m = plugin.getManager();
        CalendarManager.Status st = m.getStatus(p.getUniqueId(), day);
        String state = st.name().toLowerCase();

        String itemKey;
        if (st == CalendarManager.Status.CLAIMED) itemKey = "claimed";
        else if (st == CalendarManager.Status.EXPIRED) itemKey = "expired";
        else if (day == 24) itemKey = "special";
        else itemKey = (st == CalendarManager.Status.AVAILABLE) ? "available" : "locked";

        ItemStack item = baseItem(c.getConfigurationSection("items." + itemKey), day);
        ItemMeta meta = item.getItemMeta();
        if (meta == null) return item;

        String time = "";
        if (st == CalendarManager.Status.LOCKED) {
            time = m.formatDuration(m.untilUnlock(day));
        }

        String name = c.getString("names." + state, "&fRegalo &8· &7&lDía {day}");
        meta.setDisplayName(Colors.c(replace(plugin, name, day, time, null, null)));

        List<String> lore = new ArrayList<>();
        for (String line : c.getStringList("lore." + state)) {
            lore.add(Colors.c(replace(plugin, line, day, time, null, null)));
        }
        meta.setLore(lore);
        item.setItemMeta(meta);
        return item;
    }

    private static ItemStack buildEditItem(ZSCalendar plugin, int day) {
        FileConfiguration c = plugin.getConfig();
        CalendarManager m = plugin.getManager();

        ItemStack item = baseItem(c.getConfigurationSection("items." + (day == 24 ? "special" : "available")), day);
        ItemMeta meta = item.getItemMeta();
        if (meta == null) return item;

        meta.setDisplayName(Colors.c(replace(plugin, c.getString("names.edit", "&fRegalo &8· &e&lDía {day}"),
                day, "", null, null)));

        String items = String.valueOf(m.getItems(day).size());
        String cmds = String.valueOf(m.getCommands(day).size());
        List<String> lore = new ArrayList<>();
        for (String line : c.getStringList("lore.edit")) {
            lore.add(Colors.c(replace(plugin, line, day, "", items, cmds)));
        }
        meta.setLore(lore);
        item.setItemMeta(meta);
        return item;
    }

    private static String replace(ZSCalendar plugin, String s, int day, String time, String items, String cmds) {
        s = s.replace("{day}", String.valueOf(day))
                .replace("{date}", plugin.getManager().formatDate(day))
                .replace("{time}", time == null ? "" : time)
                .replace("{server}", plugin.getConfig().getString("server-name", "Servidor"));
        if (items != null) s = s.replace("{items}", items);
        if (cmds != null) s = s.replace("{cmds}", cmds);
        return s;
    }

    private static ItemStack baseItem(ConfigurationSection sec, int amount) {
        Material mat = Material.RED_WOOL;
        String texture = "";
        boolean glow = false;

        if (sec != null) {
            Material found = Material.matchMaterial(sec.getString("material", "RED_WOOL"));
            if (found != null) mat = found;
            texture = sec.getString("texture", "");
            glow = sec.getBoolean("glow", false);
        }

        ItemStack item = new ItemStack(mat, Math.max(1, Math.min(64, amount)));
        ItemMeta meta = item.getItemMeta();
        if (meta == null) return item;

        if (mat == Material.PLAYER_HEAD && texture != null && !texture.isEmpty() && meta instanceof SkullMeta) {
            applyTexture((SkullMeta) meta, texture);
        }

        if (glow) {
            Enchantment ench = Enchantment.getByKey(NamespacedKey.minecraft("unbreaking"));
            if (ench != null) meta.addEnchant(ench, 1, true);
        }
        meta.addItemFlags(ItemFlag.HIDE_ENCHANTS, ItemFlag.HIDE_ATTRIBUTES);
        item.setItemMeta(meta);
        return item;
    }

    private static void applyTexture(SkullMeta meta, String texture) {
        try {
            String url = null;
            if (texture.startsWith("http")) {
                url = texture;
            } else {
                String json = new String(Base64.getDecoder().decode(texture), StandardCharsets.UTF_8);
                Matcher m = Pattern.compile("\"url\"\\s*:\\s*\"([^\"]+)\"").matcher(json);
                if (m.find()) url = m.group(1);
            }
            if (url == null) return;

            PlayerProfile profile = Bukkit.createPlayerProfile(
                    UUID.nameUUIDFromBytes(texture.getBytes(StandardCharsets.UTF_8)), "zSCalendar");
            profile.getTextures().setSkin(new URL(url));
            meta.setOwnerProfile(profile);
        } catch (Exception ignored) {
        }
    }
              }

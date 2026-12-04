package net.zs.calendar;

import org.bukkit.Bukkit;
import org.bukkit.Material;
import org.bukkit.NamespacedKey;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.configuration.file.FileConfiguration;
import org.bukkit.enchantments.Enchantment;
import org.bukkit.entity.Player;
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
import java.util.Arrays;
import java.util.Base64;
import java.util.List;
import java.util.UUID;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

public class CalendarMenu {

    // ---------- Layout del editor de día (54 slots) ----------
    public static final int[] REWARD_SLOTS = {
            10, 11, 12, 13, 14, 15, 16,
            19, 20, 21, 22, 23, 24, 25,
            28, 29, 30, 31, 32, 33, 34};
    public static final int SLOT_INFO = 4;
    public static final int SLOT_BACK = 45;
    public static final int SLOT_PREV = 46;
    public static final int SLOT_ADD = 47;
    public static final int SLOT_CMDS = 48;
    public static final int SLOT_ICONS = 49;
    public static final int SLOT_CLEAR = 50;
    public static final int SLOT_TEST = 51;
    public static final int SLOT_NEXT = 52;
    public static final int SLOT_OPEN = 53;

    // ---------- Layout del editor principal ----------
    public static final int SLOT_MAIN_ICONS = 45;
    public static final int SLOT_MAIN_OPEN = 46;
    public static final int SLOT_MAIN_HELP = 47;
    public static final int SLOT_MAIN_PT_TOGGLE = 50;
    public static final int SLOT_MAIN_PT_MINUTES = 51;
    public static final int SLOT_MAIN_OPEN_PT = 52;
    public static final int SLOT_MAIN_RELOAD = 53;

    // ---------- Layout del editor de iconos (36 slots) ----------
    public static final int[] ICON_SLOTS = {11, 12, 13, 14, 15};
    public static final int SLOT_ICON_HELP = 22;
    public static final int SLOT_ICON_BACK = 31;

    // ---------- Holders ----------

    public abstract static class BaseHolder implements InventoryHolder {
        private Inventory inventory;

        public void setInventory(Inventory inventory) {
            this.inventory = inventory;
        }

        @Override
        public Inventory getInventory() {
            return inventory;
        }
    }

    /** Calendario del jugador o editor principal. */
    public static class CalendarHolder extends BaseHolder {
        private final boolean edit;

        public CalendarHolder(boolean edit) {
            this.edit = edit;
        }

        public boolean isEdit() {
            return edit;
        }
    }

    /** Editor de un día. */
    public static class DayHolder extends BaseHolder {
        private final int day;

        public DayHolder(int day) {
            this.day = day;
        }

        public int getDay() {
            return day;
        }
    }

    /** Editor de iconos. day = 0 → global. */
    public static class IconsHolder extends BaseHolder {
        private final int day;

        public IconsHolder(int day) {
            this.day = day;
        }

        public int getDay() {
            return day;
        }
    }

    // ---------- Abrir menús ----------

    public static void open(ZSCalendar plugin, Player p, boolean edit) {
        FileConfiguration c = plugin.getConfig();
        CalendarHolder holder = new CalendarHolder(edit);
        String title = Colors.c(edit
                ? c.getString("editor.main-title", "&8✎ Editor · Calendario de Adviento")
                : c.getString("menu.title", "&8Calendario de Adviento"));
        Inventory inv = Bukkit.createInventory(holder, 54, title);
        holder.setInventory(inv);
        fill(plugin, inv, p, edit);
        p.openInventory(inv);
    }

    public static void openDay(ZSCalendar plugin, Player p, int day) {
        DayHolder holder = new DayHolder(day);
        String title = Colors.c(plugin.getConfig().getString("editor.day-title", "&8✎ Editor · Día {day}")
                .replace("{day}", String.valueOf(day)));
        Inventory inv = Bukkit.createInventory(holder, 54, title);
        holder.setInventory(inv);
        fillDay(plugin, inv, day);
        p.openInventory(inv);
    }

    public static void openIcons(ZSCalendar plugin, Player p, int day) {
        IconsHolder holder = new IconsHolder(day);
        FileConfiguration c = plugin.getConfig();
        String title = (day == 0)
                ? c.getString("editor.icons-global-title", "&8✎ Iconos · Global")
                : c.getString("editor.icons-title", "&8✎ Iconos · Día {day}").replace("{day}", String.valueOf(day));
        Inventory inv = Bukkit.createInventory(holder, 36, Colors.c(title));
        holder.setInventory(inv);
        fillIcons(plugin, inv, day);
        p.openInventory(inv);
    }

    // ---------- Helpers de items ----------

    private static ItemStack item(Material mat, String name, String... lore) {
        ItemStack it = new ItemStack(mat);
        ItemMeta meta = it.getItemMeta();
        if (meta == null) return it;
        meta.setDisplayName(Colors.c(name));
        List<String> l = new ArrayList<>();
        for (String s : lore) l.add(Colors.c(s));
        meta.setLore(l);
        meta.addItemFlags(ItemFlag.HIDE_ATTRIBUTES, ItemFlag.HIDE_ENCHANTS);
        it.setItemMeta(meta);
        return it;
    }

    private static ItemStack filler(ZSCalendar plugin, String key, Material def) {
        Material mat = def;
        String name = plugin.getConfig().getString("editor.decor." + key);
        Material found = (name == null) ? null : Material.matchMaterial(name);
        if (found != null) mat = found;
        return item(mat, " ");
    }

    private static String cut(String s, int max) {
        return s.length() <= max ? s : s.substring(0, max - 1) + "…";
    }

    private static String label(String state) {
        switch (state) {
            case "locked":
                return "&cBloqueado";
            case "available":
                return "&aDisponible";
            case "claimed":
                return "&7Reclamado";
            case "expired":
                return "&8Expirado";
            default:
                return "&9Especial (día 24)";
        }
    }

    private static String r(String s, String... pairs) {
        for (int i = 0; i + 1 < pairs.length; i += 2) {
            s = s.replace(pairs[i], pairs[i + 1]);
        }
        return s;
    }

    // ---------- Calendario del jugador / editor principal ----------

    public static void fill(ZSCalendar plugin, Inventory inv, Player p, boolean edit) {
        CalendarManager m = plugin.getManager();
        inv.clear();

        if (edit) {
            ItemStack border = filler(plugin, "border", Material.BLACK_STAINED_GLASS_PANE);
            ItemStack a1 = filler(plugin, "accent1", Material.RED_STAINED_GLASS_PANE);
            ItemStack a2 = filler(plugin, "accent2", Material.GREEN_STAINED_GLASS_PANE);
            for (int i = 0; i < 54; i++) inv.setItem(i, border);
            for (int i = 0; i < 9; i++) {
                ItemStack a = (i % 2 == 0) ? a1 : a2;
                inv.setItem(i, a);
                inv.setItem(45 + i, a);
            }

            inv.setItem(SLOT_MAIN_ICONS, item(Material.NETHER_STAR, "&d&l✦ Iconos globales",
                    "&8EDITOR &7| &8Iconos",
                    "",
                    "&7Cambia el ícono de cada estado",
                    "&7para &ftodos los días&7.",
                    "",
                    "&d▸ Clic: &7abrir editor de iconos"));

            // ----- Días abiertos -----
            boolean openOn = m.isOpenDaysEnabled();
            inv.setItem(SLOT_MAIN_OPEN, item(openOn ? Material.ENDER_EYE : Material.ENDER_PEARL,
                    "&6&l✦ Días abiertos: " + (openOn ? "&a&lACTIVADO" : "&c&lDESACTIVADO"),
                    "&8EDITOR &7| &8Recuperación",
                    "",
                    "&7Días que se reclaman &fsin importar",
                    "&7&fla fecha&7, para quienes se los",
                    "&7perdieron.",
                    "",
                    "&e✎ Estado:",
                    " &8▪ &7Función: " + (openOn ? "&aActivada" : "&cDesactivada"),
                    " &8▪ &7Días: &f" + m.formatDays(m.getOpenDays()),
                    "",
                    "&e▸ Clic: &7" + (openOn ? "desactivar" : "activar"),
                    "",
                    "&8Elige los días desde el editor de",
                    "&8cada día o con &f/zscalendar opendays"));

            inv.setItem(SLOT_MAIN_HELP, item(Material.BOOK, "&e&lℹ Ayuda",
                    "&8EDITOR &7| &8Información",
                    "",
                    "&e✎ Cómo usarlo:",
                    " &8▪ &7Clic en un día: &fabrir su editor",
                    " &8▪ &7Ahí agregas ítems, comandos",
                    " &8▪ &7e íconos de ese regalo.",
                    "",
                    "&e▸ Clic: &7ver comandos en el chat"));

            boolean req = m.isPlaytimeRequired();
            int min = m.getRequiredMinutes();
            inv.setItem(SLOT_MAIN_PT_TOGGLE, item(req ? Material.LIME_DYE : Material.GRAY_DYE,
                    "&e&l◷ Tiempo jugado: " + (req ? "&a&lACTIVADO" : "&c&lDESACTIVADO"),
                    "&8EDITOR &7| &8Requisito",
                    "",
                    "&7Pide tiempo jugado en el día para",
                    "&7poder reclamar el regalo.",
                    "",
                    "&e✎ Estado:",
                    " &8▪ &7Requisito: " + (req ? "&aActivado" : "&cDesactivado"),
                    " &8▪ &7Minutos: &f" + min,
                    "",
                    "&e▸ Clic: &7" + (req ? "desactivar" : "activar")));
            inv.setItem(SLOT_MAIN_PT_MINUTES, item(Material.CLOCK,
                    "&e&l◷ Minutos requeridos: &f" + min,
                    "&8EDITOR &7| &8Requisito",
                    "",
                    "&7Minutos que hay que jugar en el",
                    "&7día para reclamar el regalo.",
                    "",
                    "&e✎ Valor actual:",
                    " &8▪ &f" + min + " &7minutos",
                    "",
                    "&a▸ Clic izquierdo: &7+5 minutos",
                    "&c▸ Clic derecho: &7-5 minutos",
                    "&e▸ Shift+izquierdo: &7+1 minuto",
                    "&e▸ Shift+derecho: &7-1 minuto",
                    "",
                    "&8Comando: &f/zscalendar playtime <min>"));

            boolean ign = m.isIgnorePlaytime();
            inv.setItem(SLOT_MAIN_OPEN_PT, item(ign ? Material.LIME_DYE : Material.GRAY_DYE,
                    "&6&l◷ Abiertos sin tiempo: " + (ign ? "&a&lSÍ" : "&c&lNO"),
                    "&8EDITOR &7| &8Recuperación",
                    "",
                    "&7Si está en &aSÍ&7, los días abiertos",
                    "&7no piden el tiempo jugado mínimo.",
                    "",
                    "&e✎ Estado:",
                    " &8▪ &7Sin requisito de tiempo: " + (ign ? "&aSí" : "&cNo"),
                    "",
                    "&e▸ Clic: &7cambiar"));

            inv.setItem(SLOT_MAIN_RELOAD, item(Material.COMPARATOR, "&a&l⟳ Recargar",
                    "&8EDITOR &7| &8Config",
                    "",
                    "&7Recarga el &fconfig.yml&7.",
                    "",
                    "&a▸ Clic: &7recargar"));
        } else {
            fillGray(plugin, inv);
            placeInfoItems(plugin, inv, p);
        }

        for (int day = 1; day <= 24; day++) {
            int slot = m.getSlot(day);
            if (slot < 0 || slot >= inv.getSize()) continue;
            inv.setItem(slot, edit ? buildEditItem(plugin, day) : buildItem(plugin, p, day));
        }
    }

    /** Paneles grises en todos los slots (después se colocan encima los días y los ítems). */
    private static void fillGray(ZSCalendar plugin, Inventory inv) {
        FileConfiguration c = plugin.getConfig();
        if (!c.getBoolean("menu.filler.enabled", true)) return;

        Material mat = Material.matchMaterial(c.getString("menu.filler.material", "GRAY_STAINED_GLASS_PANE"));
        if (mat == null) mat = Material.GRAY_STAINED_GLASS_PANE;

        ItemStack pane = item(mat, " ");
        for (int i = 0; i < inv.getSize(); i++) {
            inv.setItem(i, pane);
        }
    }

    /** Libro de progreso, estrella de cuenta atrás y reloj de tiempo jugado. */
    private static void placeInfoItems(ZSCalendar plugin, Inventory inv, Player p) {
        FileConfiguration c = plugin.getConfig();
        CalendarManager m = plugin.getManager();
        UUID id = p.getUniqueId();

        int today = m.todayDay();
        String todayTxt = today > 0 ? "Día " + today : "—";
        String mark = today > 0 ? (m.isClaimed(id, today) ? "&a✔" : "&c✖") : "";

        long left = m.daysUntil(m.getBigGiftDay());
        String leftTxt = left > 1 ? left + " días" : (left == 1 ? "1 día" : (left == 0 ? "¡Hoy!" : "¡Ya pasó!"));

        long cur = m.getTodayMinutes(id);
        int req = m.getRequiredMinutes();
        int percent = (int) Math.min(100, cur * 100 / req);
        int filled = Math.min(10, percent / 10);
        String bar = "&a" + "■".repeat(filled) + "&7" + "■".repeat(10 - filled);

        String[] pairs = {
                "{opened}", String.valueOf(m.countClaimed(id)),
                "{total}", "24",
                "{today}", todayTxt,
                "{mark}", mark,
                "{lost}", String.valueOf(m.countExpired(id)),
                "{left}", leftTxt,
                "{big}", String.valueOf(m.getBigGiftDay()),
                "{current}", String.valueOf(cur),
                "{required}", String.valueOf(req),
                "{remaining}", String.valueOf(Math.max(0, req - cur)),
                "{percent}", String.valueOf(percent),
                "{bar}", bar
        };

        for (String key : new String[]{"progress", "countdown", "playtime"}) {
            ConfigurationSection s = c.getConfigurationSection("menu.info." + key);
            if (s == null) continue;

            int slot = s.getInt("slot", -1);
            if (slot < 0 || slot >= inv.getSize()) continue;
            if (key.equals("playtime") && !m.isPlaytimeRequired()) continue;

            Material mat = Material.matchMaterial(s.getString("material", "PAPER"));
            if (mat == null) mat = Material.PAPER;

            ItemStack it = new ItemStack(mat);
            ItemMeta meta = it.getItemMeta();
            if (meta == null) continue;

            meta.setDisplayName(Colors.c(r(s.getString("name", key), pairs)));
            List<String> lore = new ArrayList<>();
            for (String line : s.getStringList("lore")) {
                lore.add(Colors.c(r(line, pairs)));
            }
            meta.setLore(lore);
            meta.addItemFlags(ItemFlag.HIDE_ATTRIBUTES, ItemFlag.HIDE_ENCHANTS);
            it.setItemMeta(meta);
            inv.setItem(slot, it);
        }
    }

    // ---------- Editor de un día ----------

    public static void fillDay(ZSCalendar plugin, Inventory inv, int day) {
        CalendarManager m = plugin.getManager();
        FileConfiguration c = plugin.getConfig();
        inv.clear();

        ItemStack border = filler(plugin, "border", Material.BLACK_STAINED_GLASS_PANE);
        ItemStack a1 = filler(plugin, "accent1", Material.RED_STAINED_GLASS_PANE);
        ItemStack a2 = filler(plugin, "accent2", Material.GREEN_STAINED_GLASS_PANE);

        for (int i = 0; i < 54; i++) inv.setItem(i, border);
        for (int i = 0; i < 9; i++) {
            ItemStack a = (i % 2 == 0) ? a1 : a2;
            inv.setItem(i, a);
            inv.setItem(36 + i, a);
        }

        List<ItemStack> items = m.getItems(day);
        List<String> cmds = m.getCommands(day);
        boolean inList = m.isInOpenList(day);

        // ----- Info del día -----
        ItemStack info = icon(plugin, day, day == 24 ? "special" : "available", day);
        ItemMeta im = info.getItemMeta();
        if (im != null) {
            im.setDisplayName(Colors.c("&fRegalo &8· &e&lDía " + day));
            im.setLore(Colors.c(Arrays.asList(
                    "&8EDITOR &7| &8" + c.getString("server-name", "Servidor"),
                    "",
                    "&e✎ Resumen:",
                    " &8▪ &7Fecha: &e" + m.formatDate(day),
                    " &8▪ &7Abierto: " + (inList ? "&aSí" : "&7No"),
                    " &8▪ &7Ítems: &f" + items.size() + "&8/&f" + CalendarManager.MAX_ITEMS,
                    " &8▪ &7Comandos: &f" + cmds.size(),
                    "",
                    "&7Usa los botones de abajo para",
                    "&7editar este regalo.")));
            info.setItemMeta(im);
        }
        inv.setItem(SLOT_INFO, info);

        // ----- Recompensas -----
        for (int i = 0; i < REWARD_SLOTS.length; i++) {
            if (i < items.size()) {
                inv.setItem(REWARD_SLOTS[i], rewardView(items.get(i)));
            } else {
                inv.setItem(REWARD_SLOTS[i], item(Material.GRAY_STAINED_GLASS_PANE, "&7Slot vacío",
                        "&8Shift+clic a un ítem de tu inventario",
                        "&8o clic aquí con un ítem en el cursor."));
            }
        }

        // ----- Botones -----
        inv.setItem(SLOT_BACK, item(Material.ARROW, "&c« &fVolver",
                "&8EDITOR &7| &8Navegación",
                "",
                "&7Vuelve al editor principal.",
                "",
                "&c▸ Clic: &7volver"));

        if (day > 1) {
            inv.setItem(SLOT_PREV, item(Material.SPECTRAL_ARROW, "&e◂ &fDía " + (day - 1),
                    "&7Editar el día anterior.", "", "&e▸ Clic: &7ir al día " + (day - 1)));
        }
        if (day < 24) {
            inv.setItem(SLOT_NEXT, item(Material.SPECTRAL_ARROW, "&e▸ &fDía " + (day + 1),
                    "&7Editar el día siguiente.", "", "&e▸ Clic: &7ir al día " + (day + 1)));
        }

        inv.setItem(SLOT_ADD, item(Material.LIME_DYE, "&a&l+ Agregar ítem",
                "&8EDITOR &7| &8Recompensas",
                "",
                "&7Agrega el ítem que tienes en",
                "&7la mano como recompensa.",
                "",
                "&a▸ Clic: &7agregar ítem en mano",
                "",
                "&8También puedes hacer shift+clic",
                "&8a un ítem de tu inventario, o",
                "&8clic en un slot vacío con el",
                "&8ítem en el cursor."));

        List<String> cl = new ArrayList<>();
        cl.add("&8EDITOR &7| &8Comandos");
        cl.add("");
        cl.add("&7Se ejecutan desde la consola.");
        cl.add("&7Usa &f{player} &7para el jugador.");
        cl.add("");
        if (cmds.isEmpty()) {
            cl.add(" &8▪ &7Sin comandos");
        } else {
            int shown = Math.min(cmds.size(), 6);
            for (int i = 0; i < shown; i++) {
                cl.add(" &8▪ &e" + (i + 1) + ". &7" + cut(cmds.get(i), 28));
            }
            if (cmds.size() > shown) {
                cl.add(" &8… &7y &f" + (cmds.size() - shown) + " &7más");
            }
        }
        cl.add("");
        cl.add("&a▸ Clic izquierdo: &7agregar (por chat)");
        cl.add("&c▸ Clic derecho: &7quitar el último");
        cl.add("&e▸ Shift+izquierdo: &7ver todos en chat");
        cl.add("&4▸ Shift+derecho: &7borrar todos");
        inv.setItem(SLOT_CMDS, item(Material.COMMAND_BLOCK, "&6&l⌨ Comandos", cl.toArray(new String[0])));

        inv.setItem(SLOT_ICONS, item(Material.PAINTING, "&d&l✦ Iconos del día",
                "&8EDITOR &7| &8Iconos",
                "",
                "&7Cambia el ícono de este regalo",
                "&7según su estado (bloqueado,",
                "&7disponible, reclamado...).",
                "",
                "&d▸ Clic: &7abrir editor de iconos"));

        inv.setItem(SLOT_CLEAR, item(Material.BARRIER, "&c&l✖ Vaciar ítems",
                "&8EDITOR &7| &8Recompensas",
                "",
                "&7Elimina &ftodos los ítems&7 de",
                "&7este día.",
                "",
                "&c▸ Shift+clic: &7confirmar"));

        inv.setItem(SLOT_TEST, item(Material.FIREWORK_ROCKET, "&b&l✔ Probar reclamo",
                "&8EDITOR &7| &8Vista previa",
                "",
                "&7Muestra el título, los mensajes",
                "&7y los efectos de este día sin",
                "&7entregar la recompensa.",
                "",
                "&b▸ Clic: &7probar"));

        inv.setItem(SLOT_OPEN, item(inList ? Material.ENDER_EYE : Material.ENDER_PEARL,
                "&6&l✦ Día abierto: " + (inList ? "&a&lSÍ" : "&c&lNO"),
                "&8EDITOR &7| &8Recuperación",
                "",
                "&7Si está activado, este día se puede",
                "&7reclamar &fsin importar la fecha&7.",
                "",
                "&e✎ Estado:",
                " &8▪ &7Este día: " + (inList ? "&aAbierto" : "&cNormal"),
                " &8▪ &7Función general: " + (m.isOpenDaysEnabled() ? "&aActivada" : "&cDesactivada"),
                "",
                "&e▸ Clic: &7" + (inList ? "cerrar" : "abrir") + " este día"));
    }

    private static ItemStack rewardView(ItemStack original) {
        ItemStack it = original.clone();
        ItemMeta meta = it.getItemMeta();
        if (meta == null) return it;
        List<String> lore = new ArrayList<>();
        if (meta.hasLore() && meta.getLore() != null) lore.addAll(meta.getLore());
        lore.add("");
        lore.add(Colors.c("&8&m                    "));
        lore.add(Colors.c("&e▸ Clic izquierdo: &7obtener copia"));
        lore.add(Colors.c("&c▸ Clic derecho: &7quitar"));
        meta.setLore(lore);
        it.setItemMeta(meta);
        return it;
    }

    // ---------- Editor de iconos ----------

    public static void fillIcons(ZSCalendar plugin, Inventory inv, int day) {
        FileConfiguration c = plugin.getConfig();
        inv.clear();

        ItemStack border = filler(plugin, "border", Material.BLACK_STAINED_GLASS_PANE);
        ItemStack a1 = filler(plugin, "accent1", Material.RED_STAINED_GLASS_PANE);
        ItemStack a2 = filler(plugin, "accent2", Material.GREEN_STAINED_GLASS_PANE);

        for (int i = 0; i < 36; i++) inv.setItem(i, border);
        for (int i = 0; i < 9; i++) {
            ItemStack a = (i % 2 == 0) ? a1 : a2;
            inv.setItem(i, a);
            inv.setItem(27 + i, a);
        }

        String scope = (day == 0) ? "&fGlobal &7(todos los días)" : "&fDía " + day;

        for (int i = 0; i < ICON_SLOTS.length; i++) {
            String state = CalendarManager.STATES[i];
            ItemStack it = icon(plugin, day, state, Math.max(1, day));
            ItemMeta meta = it.getItemMeta();
            if (meta != null) {
                boolean custom = day > 0 && c.isSet("rewards." + day + ".icons." + state + ".material");
                List<String> lore = new ArrayList<>();
                lore.add("&8ICONO &7| &8" + state);
                lore.add("");
                lore.add("&e✎ Información:");
                lore.add(" &8▪ &7Estado: " + label(state));
                lore.add(" &8▪ &7Alcance: " + scope);
                if (day > 0) {
                    lore.add(" &8▪ &7Ícono: " + (custom ? "&aPersonalizado" : "&7Global"));
                }
                lore.add("");
                lore.add("&a▸ Clic izquierdo: &7usar el ítem de tu mano");
                lore.add("&c▸ Clic derecho: &7restablecer");
                meta.setDisplayName(Colors.c("&f&lIcono &8· " + label(state)));
                meta.setLore(Colors.c(lore));
                it.setItemMeta(meta);
            }
            inv.setItem(ICON_SLOTS[i], it);
        }

        inv.setItem(SLOT_ICON_HELP, item(Material.PAPER, "&e&lℹ Cómo usar",
                "&8EDITOR &7| &8Información",
                "",
                "&e✎ Cabeza personalizada:",
                " &8▪ &7Ponte la cabeza en la mano",
                " &8▪ &7(de minecraft-heads, por ej.)",
                " &8▪ &7y haz clic en el estado.",
                "",
                "&e✎ Otros ítems:",
                " &8▪ &7También sirve cualquier ítem,",
                " &8▪ &7se usará su material.",
                "",
                "&8Comando: &f/zscalendar icon <estado> [día]"));

        inv.setItem(SLOT_ICON_BACK, item(Material.ARROW, "&c« &fVolver",
                "&7Volver al editor.", "", "&c▸ Clic: &7volver"));
    }

    // ---------- Items del calendario ----------

    private static ItemStack buildItem(ZSCalendar plugin, Player p, int day) {
        FileConfiguration c = plugin.getConfig();
        CalendarManager m = plugin.getManager();
        UUID id = p.getUniqueId();
        CalendarManager.Status st = m.getStatus(id, day);
        String state = st.name().toLowerCase();

        String itemKey;
        if (st == CalendarManager.Status.CLAIMED) itemKey = "claimed";
        else if (st == CalendarManager.Status.EXPIRED) itemKey = "expired";
        else if (day == 24) itemKey = "special";
        else itemKey = (st == CalendarManager.Status.AVAILABLE) ? "available" : "locked";

        ItemStack item = icon(plugin, day, itemKey, day);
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
            String token = line.trim();

            // {opendays}: se reemplaza por las líneas de "día abierto"
            if (token.equals("{opendays}")) {
                if (st == CalendarManager.Status.AVAILABLE && m.isOpenDay(day)) {
                    for (String l2 : c.getStringList("lore.open-day")) {
                        lore.add(Colors.c(replace(plugin, l2, day, time, null, null)));
                    }
                }
                continue;
            }

            // {playtime}: se reemplaza por las líneas de tiempo jugado
            if (token.equals("{playtime}")) {
                if (st == CalendarManager.Status.AVAILABLE && m.isPlaytimeRequiredFor(day)) {
                    long cur = m.getTodayMinutes(id);
                    int req = m.getRequiredMinutes();
                    String key = (cur >= req) ? "lore.playtime-ok" : "lore.playtime-missing";
                    for (String l2 : c.getStringList(key)) {
                        String text = replace(plugin, l2, day, time, null, null);
                        text = r(text,
                                "{current}", String.valueOf(cur),
                                "{required}", String.valueOf(req),
                                "{remaining}", String.valueOf(Math.max(0, req - cur)));
                        lore.add(Colors.c(text));
                    }
                }
                continue;
            }

            lore.add(Colors.c(replace(plugin, line, day, time, null, null)));
        }
        meta.setLore(lore);
        item.setItemMeta(meta);
        return item;
    }

    private static ItemStack buildEditItem(ZSCalendar plugin, int day) {
        FileConfiguration c = plugin.getConfig();
        CalendarManager m = plugin.getManager();

        ItemStack item = icon(plugin, day, day == 24 ? "special" : "available", day);
        ItemMeta meta = item.getItemMeta();
        if (meta == null) return item;

        meta.setDisplayName(Colors.c(replace(plugin, c.getString("names.edit", "&fRegalo &8· &e&lDía {day}"),
                day, "", null, null)));

        String items = String.valueOf(m.getItems(day).size());
        String cmds = String.valueOf(m.getCommands(day).size());
        String open = m.isInOpenList(day) ? "Sí" : "No";
        List<String> lore = new ArrayList<>();
        for (String line : c.getStringList("lore.edit")) {
            lore.add(Colors.c(replace(plugin, line, day, "", items, cmds).replace("{open}", open)));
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

    // ---------- Íconos ----------

    /**
     * Construye el ícono de un estado. Si el día tiene un ícono propio para ese estado
     * lo usa; si no, usa el global (items.<estado>).
     */
    public static ItemStack icon(ZSCalendar plugin, int day, String key, int amount) {
        FileConfiguration c = plugin.getConfig();

        Material mat = Material.RED_WOOL;
        String texture = "";
        boolean glow = false;

        ConfigurationSection g = c.getConfigurationSection("items." + key);
        if (g != null) {
            Material found = Material.matchMaterial(g.getString("material", "RED_WOOL"));
            if (found != null) mat = found;
            texture = g.getString("texture", "");
            glow = g.getBoolean("glow", false);
        }

        if (day > 0) {
            ConfigurationSection o = c.getConfigurationSection("rewards." + day + ".icons." + key);
            if (o != null && o.isSet("material")) {
                Material found = Material.matchMaterial(o.getString("material", ""));
                if (found != null) {
                    mat = found;
                    texture = o.getString("texture", "");
                }
            }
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

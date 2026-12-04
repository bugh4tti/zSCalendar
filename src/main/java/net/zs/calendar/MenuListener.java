package net.zs.calendar;

import org.bukkit.Bukkit;
import org.bukkit.Material;
import org.bukkit.entity.Firework;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.entity.EntityDamageByEntityEvent;
import org.bukkit.event.inventory.InventoryClickEvent;
import org.bukkit.event.inventory.InventoryDragEvent;
import org.bukkit.event.player.AsyncPlayerChatEvent;
import org.bukkit.event.player.PlayerJoinEvent;
import org.bukkit.event.player.PlayerQuitEvent;
import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.InventoryHolder;
import org.bukkit.inventory.ItemStack;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

public class MenuListener implements Listener {

    private final ZSCalendar plugin;

    public MenuListener(ZSCalendar plugin) {
        this.plugin = plugin;
    }

    // ---------- Utilidades ----------

    private void sound(Player p, String key) {
        String s = plugin.getConfig().getString("sounds." + key);
        if (s == null || s.isEmpty()) return;
        try {
            p.playSound(p.getLocation(), s, 1f, 1f);
        } catch (Exception ignored) {
        }
    }

    private void later(Runnable r) {
        Bukkit.getScheduler().runTask(plugin, r);
    }

    private boolean isAdmin(Player p) {
        return p.hasPermission("zscalendar.admin");
    }

    private String itemName(ItemStack it) {
        String n = it.getType().name();
        if (it.hasItemMeta() && it.getItemMeta() != null && it.getItemMeta().hasDisplayName()) {
            n = it.getItemMeta().getDisplayName();
        }
        return n + " &7x" + it.getAmount();
    }

    private int indexOfRewardSlot(int raw) {
        for (int i = 0; i < CalendarMenu.REWARD_SLOTS.length; i++) {
            if (CalendarMenu.REWARD_SLOTS[i] == raw) return i;
        }
        return -1;
    }

    // ---------- Tiempo jugado: conexión y desconexión ----------

    @EventHandler
    public void onJoin(PlayerJoinEvent e) {
        plugin.getManager().startSession(e.getPlayer().getUniqueId());
    }

    @EventHandler
    public void onQuit(PlayerQuitEvent e) {
        plugin.getPrompts().remove(e.getPlayer().getUniqueId());
        plugin.getManager().endSession(e.getPlayer().getUniqueId());
    }

    // ---------- Clics ----------

    @EventHandler
    public void onClick(InventoryClickEvent e) {
        InventoryHolder h = e.getInventory().getHolder();
        if (!(h instanceof CalendarMenu.BaseHolder)) return;

        e.setCancelled(true);

        if (!(e.getWhoClicked() instanceof Player)) return;
        Player p = (Player) e.getWhoClicked();
        Inventory top = e.getInventory();
        int raw = e.getRawSlot();
        if (raw < 0) return;

        if (h instanceof CalendarMenu.DayHolder) {
            handleDay((CalendarMenu.DayHolder) h, p, top, raw, e);
            return;
        }

        if (raw >= top.getSize()) return;

        if (h instanceof CalendarMenu.IconsHolder) {
            handleIcons((CalendarMenu.IconsHolder) h, p, top, raw, e);
            return;
        }

        handleCalendar((CalendarMenu.CalendarHolder) h, p, top, raw, e);
    }

    // ----- Calendario del jugador / editor principal -----

    private void handleCalendar(CalendarMenu.CalendarHolder holder, Player p, Inventory top, int raw,
                                InventoryClickEvent e) {
        CalendarManager m = plugin.getManager();

        if (holder.isEdit()) {
            if (!isAdmin(p)) return;

            if (raw == CalendarMenu.SLOT_MAIN_ICONS) {
                sound(p, "click");
                later(() -> CalendarMenu.openIcons(plugin, p, 0));
                return;
            }
            if (raw == CalendarMenu.SLOT_MAIN_OPEN) {
                boolean on = !m.isOpenDaysEnabled();
                m.setOpenDaysEnabled(on);
                if (on) {
                    p.sendMessage(plugin.msg("open-days-enabled", "{days}", m.formatDays(m.getOpenDays())));
                } else {
                    p.sendMessage(plugin.msg("open-days-disabled"));
                }
                sound(p, "success");
                CalendarMenu.fill(plugin, top, p, true);
                return;
            }
            if (raw == CalendarMenu.SLOT_MAIN_HELP) {
                sound(p, "click");
                for (String line : plugin.getConfig().getStringList("messages.help")) {
                    p.sendMessage(Colors.c(line));
                }
                return;
            }
            if (raw == CalendarMenu.SLOT_MAIN_PT_TOGGLE) {
                boolean on = !m.isPlaytimeRequired();
                m.setPlaytimeEnabled(on);
                if (on) {
                    p.sendMessage(plugin.msg("playtime-enabled", "{minutes}", String.valueOf(m.getRequiredMinutes())));
                } else {
                    p.sendMessage(plugin.msg("playtime-disabled"));
                }
                sound(p, "success");
                CalendarMenu.fill(plugin, top, p, true);
                return;
            }
            if (raw == CalendarMenu.SLOT_MAIN_PT_MINUTES) {
                int step = e.isShiftClick() ? 1 : 5;
                int delta = e.isRightClick() ? -step : step;
                m.setRequiredMinutes(m.getRequiredMinutes() + delta);
                sound(p, "click");
                CalendarMenu.fill(plugin, top, p, true);
                return;
            }
            if (raw == CalendarMenu.SLOT_MAIN_OPEN_PT) {
                boolean on = !m.isIgnorePlaytime();
                m.setIgnorePlaytime(on);
                p.sendMessage(plugin.msg(on ? "open-days-playtime-on" : "open-days-playtime-off"));
                sound(p, "success");
                CalendarMenu.fill(plugin, top, p, true);
                return;
            }
            if (raw == CalendarMenu.SLOT_MAIN_RELOAD) {
                plugin.reloadAll();
                p.sendMessage(plugin.msg("reloaded"));
                sound(p, "success");
                CalendarMenu.fill(plugin, top, p, true);
                return;
            }

            int day = m.dayAtSlot(raw);
            if (day < 1) return;
            sound(p, "click");
            later(() -> CalendarMenu.openDay(plugin, p, day));
            return;
        }

        // ----- Modo jugador -----
        int day = m.dayAtSlot(raw);
        if (day < 1) return;

        CalendarManager.Status st = m.getStatus(p.getUniqueId(), day);
        switch (st) {
            case AVAILABLE:
                if (!m.hasEnoughPlaytime(p.getUniqueId(), day)) {
                    long cur = m.getTodayMinutes(p.getUniqueId());
                    int req = m.getRequiredMinutes();
                    p.sendMessage(plugin.raw("not-enough-playtime",
                            "{required}", String.valueOf(req),
                            "{current}", String.valueOf(cur),
                            "{remaining}", String.valueOf(Math.max(0, req - cur))));
                    sound(p, "denied");
                    break;
                }
                m.claim(p, day);
                ClaimMessages.send(plugin, p, day);
                ClaimEffects.play(plugin, p, day);
                CalendarMenu.fill(plugin, top, p, false);
                break;
            case LOCKED:
                p.sendMessage(plugin.msg("locked", "{day}", String.valueOf(day),
                        "{time}", m.formatDuration(m.untilUnlock(day))));
                sound(p, "denied");
                break;
            case CLAIMED:
                p.sendMessage(plugin.msg("already-claimed", "{day}", String.valueOf(day)));
                sound(p, "denied");
                break;
            case EXPIRED:
                p.sendMessage(plugin.msg("expired", "{day}", String.valueOf(day)));
                sound(p, "denied");
                break;
        }
    }

    // ----- Editor de un día -----

    private void handleDay(CalendarMenu.DayHolder holder, Player p, Inventory top, int raw, InventoryClickEvent e) {
        if (!isAdmin(p)) return;

        CalendarManager m = plugin.getManager();
        final int day = holder.getDay();

        // Inventario del jugador: shift+clic agrega el ítem como recompensa
        if (raw >= top.getSize()) {
            if (e.isShiftClick()) addReward(p, day, e.getCurrentItem(), top);
            return;
        }

        // Slots de recompensas
        int idx = indexOfRewardSlot(raw);
        if (idx >= 0) {
            List<ItemStack> items = m.getItems(day);
            if (idx < items.size()) {
                if (e.isRightClick()) {
                    items.remove(idx);
                    m.setItems(day, items);
                    p.sendMessage(plugin.msg("item-removed", "{day}", String.valueOf(day),
                            "{n}", String.valueOf(idx + 1)));
                    sound(p, "click");
                } else {
                    Map<Integer, ItemStack> left = p.getInventory().addItem(items.get(idx).clone());
                    for (ItemStack l : left.values()) {
                        p.getWorld().dropItemNaturally(p.getLocation(), l);
                    }
                    p.sendMessage(plugin.msg("hand-copy"));
                    sound(p, "success");
                }
                CalendarMenu.fillDay(plugin, top, day);
            } else {
                addReward(p, day, e.getCursor(), top);
            }
            return;
        }

        if (raw == CalendarMenu.SLOT_BACK) {
            sound(p, "click");
            later(() -> CalendarMenu.open(plugin, p, true));

        } else if (raw == CalendarMenu.SLOT_PREV && day > 1) {
            sound(p, "click");
            later(() -> CalendarMenu.openDay(plugin, p, day - 1));

        } else if (raw == CalendarMenu.SLOT_NEXT && day < 24) {
            sound(p, "click");
            later(() -> CalendarMenu.openDay(plugin, p, day + 1));

        } else if (raw == CalendarMenu.SLOT_ADD) {
            addReward(p, day, p.getInventory().getItemInMainHand(), top);

        } else if (raw == CalendarMenu.SLOT_CMDS) {
            handleCommandsButton(p, day, top, e);

        } else if (raw == CalendarMenu.SLOT_ICONS) {
            sound(p, "click");
            later(() -> CalendarMenu.openIcons(plugin, p, day));

        } else if (raw == CalendarMenu.SLOT_OPEN) {
            boolean nowOpen = m.toggleOpenDay(day);
            p.sendMessage(plugin.msg(nowOpen ? "open-day-on" : "open-day-off", "{day}", String.valueOf(day)));
            if (nowOpen && !m.isOpenDaysEnabled()) {
                p.sendMessage(plugin.msg("open-days-master-off"));
            }
            sound(p, "success");
            CalendarMenu.fillDay(plugin, top, day);

        } else if (raw == CalendarMenu.SLOT_CLEAR) {
            if (!e.isShiftClick()) {
                p.sendMessage(plugin.msg("need-shift"));
                sound(p, "denied");
                return;
            }
            m.setItems(day, new ArrayList<>());
            p.sendMessage(plugin.msg("items-cleared", "{day}", String.valueOf(day)));
            sound(p, "click");
            CalendarMenu.fillDay(plugin, top, day);

        } else if (raw == CalendarMenu.SLOT_TEST) {
            later(() -> {
                p.closeInventory();
                ClaimMessages.send(plugin, p, day);
                ClaimEffects.play(plugin, p, day);
            });
        }
    }

    private void addReward(Player p, int day, ItemStack it, Inventory top) {
        if (it == null || it.getType() == Material.AIR) {
            p.sendMessage(plugin.msg("need-item"));
            sound(p, "denied");
            return;
        }
        if (!plugin.getManager().addItem(day, it)) {
            p.sendMessage(plugin.msg("items-full", "{max}", String.valueOf(CalendarManager.MAX_ITEMS)));
            sound(p, "denied");
            return;
        }
        p.sendMessage(plugin.msg("item-added", "{day}", String.valueOf(day), "{item}", itemName(it)));
        sound(p, "success");
        CalendarMenu.fillDay(plugin, top, day);
    }

    private void handleCommandsButton(Player p, int day, Inventory top, InventoryClickEvent e) {
        CalendarManager m = plugin.getManager();
        List<String> cmds = m.getCommands(day);

        if (e.isShiftClick() && e.isRightClick()) {
            m.setCommands(day, new ArrayList<>());
            p.sendMessage(plugin.msg("cmds-cleared", "{day}", String.valueOf(day)));
            sound(p, "click");
            CalendarMenu.fillDay(plugin, top, day);

        } else if (e.isShiftClick()) {
            if (cmds.isEmpty()) {
                p.sendMessage(plugin.msg("cmd-list-empty"));
            } else {
                p.sendMessage(plugin.msg("cmd-list-header", "{day}", String.valueOf(day)));
                for (int i = 0; i < cmds.size(); i++) {
                    p.sendMessage(plugin.raw("cmd-list-line", "{n}", String.valueOf(i + 1), "{cmd}", cmds.get(i)));
                }
            }

        } else if (e.isRightClick()) {
            if (cmds.isEmpty()) {
                sound(p, "denied");
                return;
            }
            int n = cmds.size();
            cmds.remove(n - 1);
            m.setCommands(day, cmds);
            p.sendMessage(plugin.msg("cmd-removed", "{day}", String.valueOf(day), "{n}", String.valueOf(n)));
            sound(p, "click");
            CalendarMenu.fillDay(plugin, top, day);

        } else {
            // Clic izquierdo: pedir el comando por chat
            plugin.getPrompts().put(p.getUniqueId(), day);
            sound(p, "click");
            later(() -> {
                p.closeInventory();
                p.sendMessage(plugin.msg("prompt-command", "{day}", String.valueOf(day)));
                p.sendMessage(plugin.raw("prompt-hint"));
            });
        }
    }

    // ----- Editor de iconos -----

    private void handleIcons(CalendarMenu.IconsHolder holder, Player p, Inventory top, int raw, InventoryClickEvent e) {
        if (!isAdmin(p)) return;

        CalendarManager m = plugin.getManager();
        final int day = holder.getDay();

        if (raw == CalendarMenu.SLOT_ICON_BACK) {
            sound(p, "click");
            later(() -> {
                if (day > 0) CalendarMenu.openDay(plugin, p, day);
                else CalendarMenu.open(plugin, p, true);
            });
            return;
        }

        for (int i = 0; i < CalendarMenu.ICON_SLOTS.length; i++) {
            if (CalendarMenu.ICON_SLOTS[i] != raw) continue;

            String state = CalendarManager.STATES[i];
            String scope = (day == 0) ? "global" : "día " + day;

            if (e.isRightClick()) {
                m.clearIcon(day, state);
                p.sendMessage(plugin.msg("icon-reset", "{state}", state, "{scope}", scope));
                sound(p, "click");
            } else {
                CalendarManager.IconResult r = m.setIcon(day, state, p.getInventory().getItemInMainHand());
                switch (r) {
                    case HEAD:
                    case MATERIAL:
                        p.sendMessage(plugin.msg("icon-set", "{state}", state, "{scope}", scope));
                        sound(p, "success");
                        break;
                    case NO_TEXTURE:
                        p.sendMessage(plugin.msg("icon-no-texture"));
                        sound(p, "denied");
                        break;
                    default:
                        p.sendMessage(plugin.msg("need-item"));
                        sound(p, "denied");
                        break;
                }
            }
            CalendarMenu.fillIcons(plugin, top, day);
            return;
        }
    }

    // ---------- Arrastrar ----------

    @EventHandler
    public void onDrag(InventoryDragEvent e) {
        if (e.getInventory().getHolder() instanceof CalendarMenu.BaseHolder) {
            e.setCancelled(true);
        }
    }

    // ---------- Chat: agregar comando desde el editor ----------

    @EventHandler(priority = EventPriority.LOWEST)
    public void onChat(AsyncPlayerChatEvent e) {
        final Player p = e.getPlayer();
        Integer pending = plugin.getPrompts().get(p.getUniqueId());
        if (pending == null) return;

        e.setCancelled(true);
        plugin.getPrompts().remove(p.getUniqueId());

        final int day = pending;
        final String text = e.getMessage().trim();

        later(() -> {
            if (!isAdmin(p) || text.isEmpty() || text.equalsIgnoreCase("cancelar")) {
                p.sendMessage(plugin.msg("prompt-cancelled"));
            } else {
                String cmd = text.startsWith("/") ? text.substring(1) : text;
                List<String> list = plugin.getManager().getCommands(day);
                list.add(cmd);
                plugin.getManager().setCommands(day, list);
                p.sendMessage(plugin.msg("cmd-added", "{day}", String.valueOf(day), "{cmd}", cmd));
                sound(p, "success");
            }
            CalendarMenu.openDay(plugin, p, day);
        });
    }

    // ---------- Cohetes sin daño ----------

    /** Los cohetes del calendario son solo visuales: no hacen daño. */
    @EventHandler
    public void onFireworkDamage(EntityDamageByEntityEvent e) {
        if (e.getDamager() instanceof Firework && e.getDamager().hasMetadata(ClaimEffects.META)) {
            e.setCancelled(true);
        }
    }
}

package net.zs.calendar;

import org.bukkit.Bukkit;
import org.bukkit.Material;
import org.bukkit.entity.Firework;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.entity.EntityDamageByEntityEvent;
import org.bukkit.event.inventory.InventoryClickEvent;
import org.bukkit.event.inventory.InventoryCloseEvent;
import org.bukkit.event.inventory.InventoryDragEvent;
import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.InventoryHolder;
import org.bukkit.inventory.ItemStack;

import java.util.ArrayList;
import java.util.List;

public class MenuListener implements Listener {

    private final ZSCalendar plugin;

    public MenuListener(ZSCalendar plugin) {
        this.plugin = plugin;
    }

    private void sound(Player p, String key) {
        String s = plugin.getConfig().getString("sounds." + key, "");
        if (s == null || s.isEmpty()) return;
        try {
            p.playSound(p.getLocation(), s, 1f, 1f);
        } catch (Exception ignored) {
        }
    }

    @EventHandler
    public void onClick(InventoryClickEvent e) {
        InventoryHolder h = e.getInventory().getHolder();
        if (!(h instanceof CalendarMenu.CalendarHolder)) return;

        e.setCancelled(true);

        Inventory top = e.getInventory();
        int raw = e.getRawSlot();
        if (raw < 0 || raw >= top.getSize()) return;
        if (!(e.getWhoClicked() instanceof Player)) return;

        Player p = (Player) e.getWhoClicked();
        CalendarMenu.CalendarHolder holder = (CalendarMenu.CalendarHolder) h;
        CalendarManager m = plugin.getManager();

        int day = m.dayAtSlot(raw);
        if (day < 1) return;

        // ----- Modo editor -----
        if (holder.isEdit()) {
            if (!p.hasPermission("zscalendar.admin")) return;
            if (e.isRightClick()) {
                List<String> cmds = m.getCommands(day);
                if (cmds.isEmpty()) {
                    p.sendMessage(plugin.msg("cmd-list-empty"));
                } else {
                    p.sendMessage(plugin.msg("cmd-list-header", "{day}", String.valueOf(day)));
                    for (int i = 0; i < cmds.size(); i++) {
                        p.sendMessage(plugin.raw("cmd-list-line", "{n}", String.valueOf(i + 1), "{cmd}", cmds.get(i)));
                    }
                }
            } else {
                sound(p, "click");
                final int d = day;
                Bukkit.getScheduler().runTask(plugin, () -> CalendarMenu.openRewards(plugin, p, d));
            }
            return;
        }

        // ----- Modo jugador -----
        CalendarManager.Status st = m.getStatus(p.getUniqueId(), day);
        switch (st) {
            case AVAILABLE:
                m.claim(p, day);
                p.sendMessage(plugin.msg("claimed", "{day}", String.valueOf(day)));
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

    @EventHandler
    public void onDrag(InventoryDragEvent e) {
        if (e.getInventory().getHolder() instanceof CalendarMenu.CalendarHolder) {
            e.setCancelled(true);
        }
    }

    /** Los cohetes del calendario son solo visuales: no hacen daño. */
    @EventHandler
    public void onFireworkDamage(EntityDamageByEntityEvent e) {
        if (e.getDamager() instanceof Firework && e.getDamager().hasMetadata(ClaimEffects.META)) {
            e.setCancelled(true);
        }
    }

    @EventHandler
    public void onClose(InventoryCloseEvent e) {
        InventoryHolder h = e.getInventory().getHolder();
        if (!(h instanceof CalendarMenu.RewardHolder)) return;

        CalendarMenu.RewardHolder holder = (CalendarMenu.RewardHolder) h;
        List<ItemStack> items = new ArrayList<>();
        for (ItemStack it : e.getInventory().getContents()) {
            if (it != null && it.getType() != Material.AIR) items.add(it.clone());
        }
        plugin.getManager().setItems(holder.getDay(), items);

        if (e.getPlayer() instanceof Player) {
            ((Player) e.getPlayer()).sendMessage(plugin.msg("rewards-saved",
                    "{day}", String.valueOf(holder.getDay()),
                    "{items}", String.valueOf(items.size())));
        }
    }
}

package net.zs.calendar;

import org.bukkit.Bukkit;
import org.bukkit.OfflinePlayer;
import org.bukkit.command.Command;
import org.bukkit.command.CommandExecutor;
import org.bukkit.command.CommandSender;
import org.bukkit.command.TabCompleter;
import org.bukkit.entity.Player;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.TreeSet;
import java.util.stream.Collectors;

public class CalendarCommand implements CommandExecutor, TabCompleter {

    private final ZSCalendar plugin;

    public CalendarCommand(ZSCalendar plugin) {
        this.plugin = plugin;
    }

    private int parseDay(CommandSender sender, String s) {
        try {
            int d = Integer.parseInt(s);
            if (d >= 1 && d <= 24) return d;
        } catch (NumberFormatException ignored) {
        }
        sender.sendMessage(plugin.msg("invalid-day"));
        return -1;
    }

    private boolean admin(CommandSender sender) {
        if (sender.hasPermission("zscalendar.admin")) return true;
        sender.sendMessage(plugin.msg("no-permission"));
        return false;
    }

    private void sendHelp(CommandSender sender) {
        for (String line : plugin.getConfig().getStringList("messages.help")) {
            sender.sendMessage(Colors.c(line));
        }
    }

    @Override
    public boolean onCommand(CommandSender sender, Command command, String label, String[] args) {
        CalendarManager m = plugin.getManager();

        // /zscalendar -> abrir
        if (args.length == 0) {
            if (!(sender instanceof Player)) {
                sender.sendMessage(plugin.msg("only-players"));
                return true;
            }
            if (!sender.hasPermission("zscalendar.use")) {
                sender.sendMessage(plugin.msg("no-permission"));
                return true;
            }
            CalendarMenu.open(plugin, (Player) sender, false);
            return true;
        }

        String sub = args[0].toLowerCase();
        switch (sub) {
            case "open": {
                if (!(sender instanceof Player)) {
                    sender.sendMessage(plugin.msg("only-players"));
                    return true;
                }
                CalendarMenu.open(plugin, (Player) sender, false);
                return true;
            }

            case "help": {
                sendHelp(sender);
                return true;
            }

            case "edit": {
                if (!admin(sender)) return true;
                if (!(sender instanceof Player)) {
                    sender.sendMessage(plugin.msg("only-players"));
                    return true;
                }
                if (args.length >= 2) {
                    int day = parseDay(sender, args[1]);
                    if (day < 0) return true;
                    CalendarMenu.openDay(plugin, (Player) sender, day);
                } else {
                    CalendarMenu.open(plugin, (Player) sender, true);
                }
                return true;
            }

            case "icon":
            case "head": {
                if (!admin(sender)) return true;
                if (!(sender instanceof Player)) {
                    sender.sendMessage(plugin.msg("only-players"));
                    return true;
                }
                return handleIcon((Player) sender, args);
            }

            case "playtime":
            case "tiempo": {
                if (!admin(sender)) return true;
                return handlePlaytime(sender, args);
            }

            case "opendays":
            case "abiertos":
            case "dias": {
                if (!admin(sender)) return true;
                return handleOpenDays(sender, args);
            }

            case "reload": {
                if (!admin(sender)) return true;
                plugin.reloadAll();
                sender.sendMessage(plugin.msg("reloaded"));
                return true;
            }

            case "cmd": {
                if (!admin(sender)) return true;
                return handleCmd(sender, args);
            }

            case "reset": {
                if (!admin(sender)) return true;
                if (args.length < 2) {
                    sender.sendMessage(plugin.msg("invalid-day"));
                    return true;
                }
                OfflinePlayer target = Bukkit.getOfflinePlayer(args[1]);
                if (!target.hasPlayedBefore() && !target.isOnline()) {
                    sender.sendMessage(plugin.msg("player-not-found"));
                    return true;
                }
                if (args.length < 3 || args[2].equalsIgnoreCase("all")) {
                    m.resetAll(target.getUniqueId());
                    sender.sendMessage(plugin.msg("reset-done", "{player}", args[1], "{what}", "todo"));
                } else {
                    int day = parseDay(sender, args[2]);
                    if (day < 0) return true;
                    m.resetDay(target.getUniqueId(), day);
                    sender.sendMessage(plugin.msg("reset-done", "{player}", args[1], "{what}", "día " + day));
                }
                return true;
            }

            default: {
                sendHelp(sender);
                return true;
            }
        }
    }

    // ---------- Días abiertos ----------

    /** Convierte "1-4", "7" o "1,2,3" en una lista de días. Devuelve null si algo es inválido. */
    private List<Integer> parseDays(String[] args, int from) {
        List<Integer> out = new ArrayList<>();
        for (int i = from; i < args.length; i++) {
            for (String raw : args[i].split(",")) {
                String part = raw.trim();
                if (part.isEmpty()) continue;
                try {
                    if (part.contains("-")) {
                        String[] r = part.split("-");
                        if (r.length != 2) return null;
                        int a = Integer.parseInt(r[0].trim());
                        int b = Integer.parseInt(r[1].trim());
                        if (a > b) {
                            int t = a;
                            a = b;
                            b = t;
                        }
                        if (a < 1 || b > 24) return null;
                        for (int d = a; d <= b; d++) out.add(d);
                    } else {
                        int d = Integer.parseInt(part);
                        if (d < 1 || d > 24) return null;
                        out.add(d);
                    }
                } catch (NumberFormatException ex) {
                    return null;
                }
            }
        }
        return out.isEmpty() ? null : out;
    }

    private void sendOpenDaysStatus(CommandSender sender) {
        CalendarManager m = plugin.getManager();
        sender.sendMessage(plugin.msg("open-days-status",
                "{days}", m.formatDays(m.getOpenDays()),
                "{state}", m.isOpenDaysEnabled() ? "activado" : "desactivado",
                "{playtime}", m.isIgnorePlaytime() ? "no se pide" : "se pide"));
    }

    /** /zscalendar opendays [on|off|list|clear|add <días>|remove <días>|set <días>|playtime <on|off>] */
    private boolean handleOpenDays(CommandSender sender, String[] args) {
        CalendarManager m = plugin.getManager();

        if (args.length < 2) {
            sendOpenDaysStatus(sender);
            return true;
        }

        String a = args[1].toLowerCase();
        switch (a) {
            case "list": {
                sendOpenDaysStatus(sender);
                return true;
            }
            case "on": {
                m.setOpenDaysEnabled(true);
                sender.sendMessage(plugin.msg("open-days-enabled", "{days}", m.formatDays(m.getOpenDays())));
                return true;
            }
            case "off": {
                m.setOpenDaysEnabled(false);
                sender.sendMessage(plugin.msg("open-days-disabled"));
                return true;
            }
            case "clear": {
                m.setOpenDays(new ArrayList<>());
                sender.sendMessage(plugin.msg("open-days-updated", "{days}", m.formatDays(m.getOpenDays())));
                return true;
            }
            case "playtime": {
                if (args.length < 3 || !(args[2].equalsIgnoreCase("on") || args[2].equalsIgnoreCase("off"))) {
                    sender.sendMessage(plugin.msg("open-days-usage"));
                    return true;
                }
                // "on" = los días abiertos NO piden tiempo jugado
                boolean ignore = args[2].equalsIgnoreCase("on");
                m.setIgnorePlaytime(ignore);
                sender.sendMessage(plugin.msg(ignore ? "open-days-playtime-on" : "open-days-playtime-off"));
                return true;
            }
            case "add":
            case "remove":
            case "set": {
                List<Integer> days = parseDays(args, 2);
                if (days == null) {
                    sender.sendMessage(plugin.msg("open-days-invalid"));
                    return true;
                }
                TreeSet<Integer> set = new TreeSet<>(m.getOpenDays());
                if (a.equals("add")) {
                    set.addAll(days);
                } else if (a.equals("remove")) {
                    set.removeAll(days);
                } else {
                    set = new TreeSet<>(days);
                }
                m.setOpenDays(set);
                sender.sendMessage(plugin.msg("open-days-updated", "{days}", m.formatDays(set)));
                if (!m.isOpenDaysEnabled()) {
                    sender.sendMessage(plugin.msg("open-days-master-off"));
                }
                return true;
            }
            default: {
                sender.sendMessage(plugin.msg("open-days-usage"));
                return true;
            }
        }
    }

    /** /zscalendar playtime [on|off|set <min>|<min>] */
    private boolean handlePlaytime(CommandSender sender, String[] args) {
        CalendarManager m = plugin.getManager();

        if (args.length < 2) {
            sender.sendMessage(plugin.msg("playtime-status",
                    "{minutes}", String.valueOf(m.getRequiredMinutes()),
                    "{state}", m.isPlaytimeRequired() ? "activado" : "desactivado"));
            return true;
        }

        String a = args[1].toLowerCase();
        if (a.equals("on")) {
            m.setPlaytimeEnabled(true);
            sender.sendMessage(plugin.msg("playtime-enabled", "{minutes}", String.valueOf(m.getRequiredMinutes())));
            return true;
        }
        if (a.equals("off")) {
            m.setPlaytimeEnabled(false);
            sender.sendMessage(plugin.msg("playtime-disabled"));
            return true;
        }

        String num;
        if (a.equals("set")) {
            if (args.length < 3) {
                sender.sendMessage(plugin.msg("playtime-usage"));
                return true;
            }
            num = args[2];
        } else {
            num = args[1];
        }

        int min;
        try {
            min = Integer.parseInt(num);
        } catch (NumberFormatException ex) {
            sender.sendMessage(plugin.msg("playtime-invalid"));
            return true;
        }
        if (min < 1 || min > 1440) {
            sender.sendMessage(plugin.msg("playtime-invalid"));
            return true;
        }

        m.setRequiredMinutes(min);
        sender.sendMessage(plugin.msg("playtime-set", "{minutes}", String.valueOf(min)));
        return true;
    }

    /** /zscalendar icon [reset] <estado> [día|global] */
    private boolean handleIcon(Player p, String[] args) {
        CalendarManager m = plugin.getManager();

        boolean reset = args.length >= 2 && args[1].equalsIgnoreCase("reset");
        int idx = reset ? 2 : 1;

        if (args.length <= idx) {
            p.sendMessage(plugin.msg("icon-usage"));
            return true;
        }

        String state = args[idx].toLowerCase();
        if (!CalendarManager.isState(state)) {
            p.sendMessage(plugin.msg("icon-invalid-state"));
            return true;
        }

        int day = 0;
        if (args.length > idx + 1 && !args[idx + 1].equalsIgnoreCase("global")) {
            day = parseDay(p, args[idx + 1]);
            if (day < 0) return true;
        }
        String scope = (day == 0) ? "global" : "día " + day;

        if (reset) {
            m.clearIcon(day, state);
            p.sendMessage(plugin.msg("icon-reset", "{state}", state, "{scope}", scope));
            return true;
        }

        CalendarManager.IconResult r = m.setIcon(day, state, p.getInventory().getItemInMainHand());
        switch (r) {
            case HEAD:
            case MATERIAL:
                p.sendMessage(plugin.msg("icon-set", "{state}", state, "{scope}", scope));
                break;
            case NO_TEXTURE:
                p.sendMessage(plugin.msg("icon-no-texture"));
                break;
            default:
                p.sendMessage(plugin.msg("need-item"));
                break;
        }
        return true;
    }

    private boolean handleCmd(CommandSender sender, String[] args) {
        CalendarManager m = plugin.getManager();

        if (args.length < 3) {
            sender.sendMessage(plugin.msg("invalid-day"));
            return true;
        }

        String action = args[1].toLowerCase();
        int day = parseDay(sender, args[2]);
        if (day < 0) return true;

        switch (action) {
            case "add": {
                if (args.length < 4) {
                    sender.sendMessage(Colors.c("&cUso: /zscalendar cmd add <día> <comando>"));
                    return true;
                }
                String cmd = String.join(" ", Arrays.copyOfRange(args, 3, args.length));
                if (cmd.startsWith("/")) cmd = cmd.substring(1);
                List<String> list = m.getCommands(day);
                list.add(cmd);
                m.setCommands(day, list);
                sender.sendMessage(plugin.msg("cmd-added", "{day}", String.valueOf(day), "{cmd}", cmd));
                return true;
            }
            case "remove": {
                if (args.length < 4) {
                    sender.sendMessage(Colors.c("&cUso: /zscalendar cmd remove <día> <n>"));
                    return true;
                }
                int n;
                try {
                    n = Integer.parseInt(args[3]);
                } catch (NumberFormatException ex) {
                    sender.sendMessage(plugin.msg("cmd-invalid-index"));
                    return true;
                }
                List<String> list = m.getCommands(day);
                if (n < 1 || n > list.size()) {
                    sender.sendMessage(plugin.msg("cmd-invalid-index"));
                    return true;
                }
                list.remove(n - 1);
                m.setCommands(day, list);
                sender.sendMessage(plugin.msg("cmd-removed", "{day}", String.valueOf(day), "{n}", String.valueOf(n)));
                return true;
            }
            case "list": {
                List<String> list = m.getCommands(day);
                if (list.isEmpty()) {
                    sender.sendMessage(plugin.msg("cmd-list-empty"));
                    return true;
                }
                sender.sendMessage(plugin.msg("cmd-list-header", "{day}", String.valueOf(day)));
                for (int i = 0; i < list.size(); i++) {
                    sender.sendMessage(plugin.raw("cmd-list-line", "{n}", String.valueOf(i + 1), "{cmd}", list.get(i)));
                }
                return true;
            }
            default:
                sender.sendMessage(Colors.c("&cUso: /zscalendar cmd <add|remove|list> <día> ..."));
                return true;
        }
    }

    @Override
    public List<String> onTabComplete(CommandSender sender, Command command, String alias, String[] args) {
        List<String> out = new ArrayList<>();
        boolean admin = sender.hasPermission("zscalendar.admin");
        String sub = args.length >= 1 ? args[0].toLowerCase() : "";
        boolean isPlaytime = sub.equals("playtime") || sub.equals("tiempo");
        boolean isOpenDays = sub.equals("opendays") || sub.equals("abiertos") || sub.equals("dias");

        if (args.length == 1) {
            out.add("open");
            out.add("help");
            if (admin) out.addAll(Arrays.asList("edit", "cmd", "reset", "reload", "icon", "playtime", "opendays"));

        } else if (admin && args.length == 2 && sub.equals("edit")) {
            for (int i = 1; i <= 24; i++) out.add(String.valueOf(i));

        } else if (admin && args.length == 2 && sub.equals("cmd")) {
            out.addAll(Arrays.asList("add", "remove", "list"));

        } else if (admin && args.length == 2 && sub.equals("reset")) {
            for (Player p : Bukkit.getOnlinePlayers()) out.add(p.getName());

        } else if (admin && args.length == 2 && isPlaytime) {
            out.addAll(Arrays.asList("on", "off", "set", "30", "60", "90"));

        } else if (admin && args.length == 3 && isPlaytime && args[1].equalsIgnoreCase("set")) {
            out.addAll(Arrays.asList("30", "60", "90"));

        } else if (admin && args.length == 2 && isOpenDays) {
            out.addAll(Arrays.asList("on", "off", "list", "clear", "add", "remove", "set", "playtime"));

        } else if (admin && args.length == 3 && isOpenDays && args[1].equalsIgnoreCase("playtime")) {
            out.addAll(Arrays.asList("on", "off"));

        } else if (admin && args.length >= 3 && isOpenDays
                && (args[1].equalsIgnoreCase("add") || args[1].equalsIgnoreCase("remove")
                || args[1].equalsIgnoreCase("set"))) {
            out.addAll(Arrays.asList("1-4", "1-7", "24"));
            for (int i = 1; i <= 24; i++) out.add(String.valueOf(i));

        } else if (admin && args.length == 3 && sub.equals("cmd")) {
            for (int i = 1; i <= 24; i++) out.add(String.valueOf(i));

        } else if (admin && args.length == 3 && sub.equals("reset")) {
            out.add("all");
            for (int i = 1; i <= 24; i++) out.add(String.valueOf(i));

        } else if (admin && (sub.equals("icon") || sub.equals("head"))) {
            boolean reset = args.length >= 2 && args[1].equalsIgnoreCase("reset");
            if (args.length == 2) {
                out.add("reset");
                out.addAll(Arrays.asList(CalendarManager.STATES));
            } else if (args.length == 3 && reset) {
                out.addAll(Arrays.asList(CalendarManager.STATES));
            } else if ((args.length == 3 && !reset) || (args.length == 4 && reset)) {
                out.add("global");
                for (int i = 1; i <= 24; i++) out.add(String.valueOf(i));
            }
        }

        String last = args[args.length - 1].toLowerCase();
        return out.stream().filter(s -> s.toLowerCase().startsWith(last)).collect(Collectors.toList());
    }
}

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
                for (String line : plugin.getConfig().getStringList("messages.help")) {
                    sender.sendMessage(Colors.c(line));
                }
                return true;
            }

            case "edit": {
                if (!admin(sender)) return true;
                if (!(sender instanceof Player)) {
                    sender.sendMessage(plugin.msg("only-players"));
                    return true;
                }
                CalendarMenu.open(plugin, (Player) sender, true);
                return true;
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
                for (String line : plugin.getConfig().getStringList("messages.help")) {
                    sender.sendMessage(Colors.c(line));
                }
                return true;
            }
        }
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

        if (args.length == 1) {
            out.add("open");
            out.add("help");
            if (admin) out.addAll(Arrays.asList("edit", "cmd", "reset", "reload"));
        } else if (admin && args.length == 2 && args[0].equalsIgnoreCase("cmd")) {
            out.addAll(Arrays.asList("add", "remove", "list"));
        } else if (admin && args.length == 2 && args[0].equalsIgnoreCase("reset")) {
            for (Player p : Bukkit.getOnlinePlayers()) out.add(p.getName());
        } else if (admin && args.length == 3 && args[0].equalsIgnoreCase("cmd")) {
            for (int i = 1; i <= 24; i++) out.add(String.valueOf(i));
        } else if (admin && args.length == 3 && args[0].equalsIgnoreCase("reset")) {
            out.add("all");
            for (int i = 1; i <= 24; i++) out.add(String.valueOf(i));
        }

        String last = args[args.length - 1].toLowerCase();
        return out.stream().filter(s -> s.toLowerCase().startsWith(last)).collect(Collectors.toList());
    }
}

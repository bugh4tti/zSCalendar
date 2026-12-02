package net.zs.calendar;

import org.bukkit.ChatColor;

import java.util.ArrayList;
import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

public final class Colors {

    private static final Pattern HEX = Pattern.compile("#([A-Fa-f0-9]{6})");

    private Colors() {
    }

    public static String c(String s) {
        if (s == null) return "";
        Matcher m = HEX.matcher(s);
        StringBuffer sb = new StringBuffer();
        while (m.find()) {
            StringBuilder r = new StringBuilder("§x");
            for (char ch : m.group(1).toCharArray()) {
                r.append('§').append(ch);
            }
            m.appendReplacement(sb, Matcher.quoteReplacement(r.toString()));
        }
        m.appendTail(sb);
        return ChatColor.translateAlternateColorCodes('&', sb.toString());
    }

    public static List<String> c(List<String> list) {
        List<String> out = new ArrayList<>();
        for (String s : list) out.add(c(s));
        return out;
    }
}

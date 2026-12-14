package dev.adbox.toolkit.rom;

import java.util.*;
import java.util.regex.*;

/** A line of android-info.txt, read the way AOSP's fastboot reads it. */
public final class RomRequirement {
    private static final Pattern LINE = Pattern.compile("(require\\s+|reject\\s+)?\\s*(\\S+)\\s*=\\s*(.*)");
    private static final Pattern FOR_PRODUCT = Pattern.compile("require-for-product:\\s*(\\S+)\\s+(\\S+)\\s*=\\s*(.*)");
    public final String name, product;
    public final boolean reject;
    public final List<String> options;
    private RomRequirement(String name, String product, boolean reject, String options) {
        this.name = name.equals("board") ? "product" : name; this.product = product; this.reject = reject;
        List<String> values = new ArrayList<>();
        for (String option : options.split("\\|")) values.add(option.trim());
        this.options = Collections.unmodifiableList(values);
    }
    public static List<RomRequirement> parse(String text) {
        List<RomRequirement> found = new ArrayList<>();
        for (String raw : text.split("\n")) {
            String line = raw.trim();
            Matcher plain = LINE.matcher(line), scoped = FOR_PRODUCT.matcher(line);
            if (plain.matches()) found.add(new RomRequirement(plain.group(2), "", plain.group(1) != null && plain.group(1).trim().equals("reject"), plain.group(3)));
            else if (scoped.matches()) found.add(new RomRequirement(scoped.group(2), scoped.group(1), false, scoped.group(3)));
        }
        return found;
    }
    public boolean accepts(String value) {
        boolean match = false;
        for (String option : options) match |= option.equals(value) || option.endsWith("*") && value.startsWith(option.substring(0, option.length() - 1));
        return match != reject;
    }
}

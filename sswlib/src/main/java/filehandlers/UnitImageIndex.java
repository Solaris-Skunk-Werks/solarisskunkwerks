package filehandlers;

import common.ImageFilter;

import java.io.File;
import java.nio.file.Files;
import java.util.HashMap;
import java.util.LinkedHashSet;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.regex.Pattern;

/** Exact, separator-insensitive unit titles. Never infer a chassis from a substring. */
public final class UnitImageIndex {
    private static final ImageFilter IMAGES = new ImageFilter();
    private static final Pattern SEPARATORS = Pattern.compile("[\\s._()\"-]+");
    // Only remove recognized art labels at a title boundary. II, IIC, LAM and model numbers matter.
    private static final Pattern ART_LABEL = Pattern.compile(
            "(?i)^PP[ _-]+|[ _-]+(?:PP|line[ _-]+art|FSW|RGilClan[ _-]+v[0-9]+)$");

    private final Map<String, File> titles = new HashMap<>();
    private final Map<String, File> labelled = new HashMap<>();

    public UnitImageIndex(File directory) {
        scan(directory);
    }

    boolean isEmpty() {
        return titles.isEmpty();
    }

    private void scan(File directory) {
        File[] files = directory.listFiles();
        if (files == null) return;
        for (File file : files) {
            if (file.isDirectory()) {
                if (!Files.isSymbolicLink(file.toPath())) scan(file);
            } else if (file.isFile() && IMAGES.accept(file)) {
                String filename = file.getName();
                String title = filename.substring(0, filename.lastIndexOf('.'));
                add(titles, title, file);
                String plain = ART_LABEL.matcher(title).replaceAll("");
                if (!title.equals(plain)) add(labelled, plain, file);
            }
        }
    }

    private static void add(Map<String, File> index, String title, File file) {
        // Filesystem order varies. Break ties only between equivalent titles.
        index.merge(key(title), file, (a, b) -> a.getPath().compareTo(b.getPath()) <= 0 ? a : b);
    }

    private static String key(String value) {
        return value == null ? "" : SEPARATORS.matcher(value).replaceAll("").toLowerCase(Locale.ROOT);
    }

    private File lookup(String title) {
        return titles.getOrDefault(title, labelled.get(title));
    }

    public File find(String name, String model, String... configuredNames) {
        String chassis = key(name);
        if (chassis.isEmpty()) return null;
        String variant = key(model);
        Set<String> names = new LinkedHashSet<>();
        names.add(chassis);
        // Preserve SSW's alternate names, e.g. Timber Wolf (Mad Cat).
        int open = name.indexOf('(');
        if (open > 0 && name.trim().endsWith(")")) {
            String first = key(name.substring(0, open));
            String second = key(name.substring(open + 1, name.lastIndexOf(')')));
            if (!first.isEmpty() && !second.isEmpty()) {
                names.add(second + first);
                names.add(first);
                names.add(second);
            }
        }

        for (String configured : configuredNames) {
            String title = key(configured);
            if (!title.isEmpty() && !names.contains(title)) {
                File match = lookup(title);
                if (match != null) return match;
            }
        }
        if (!variant.isEmpty()) {
            for (String title : names) {
                File match = lookup(title + variant);
                if (match == null) match = lookup(variant + title);
                if (match != null) return match;
            }
        }
        // SSW also supports files named for a specific model code, never a bare configuration like "A".
        if (model != null && model.trim().matches("[A-Za-z][A-Za-z0-9]*-[A-Za-z0-9]*[0-9][A-Za-z0-9]*")) {
            File match = lookup(variant);
            if (match != null) return match;
        }
        for (String title : names) {
            File match = lookup(title);
            if (match != null) return match;
        }
        // A chassis code is valid only when the requested model supplies it (SHD-5M -> SHD-Shadowhawk).
        int dash = model == null ? -1 : model.indexOf('-');
        if (dash > 0) {
            String code = key(model.substring(0, dash));
            for (String title : names) {
                File match = lookup(code + title);
                if (match != null) return match;
            }
        }
        return null;
    }
}

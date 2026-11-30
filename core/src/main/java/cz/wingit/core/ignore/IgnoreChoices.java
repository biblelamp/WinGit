package cz.wingit.core.ignore;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Objects;

/**
 * The ways to ignore some new (untracked) files with {@code .gitignore} patterns: files with their names, all
 * files with their extension, or their folder. Pure: decides the patterns, writes nothing.
 */
public final class IgnoreChoices {

    /** What a choice ignores. */
    public enum Kind {
        /** Files with the names of the given files, in any folder. */
        FILES,
        /** All files with the extension the given files share, anywhere. */
        EXTENSION,
        /** The folder that holds all the given files. */
        FOLDER
    }

    /**
     * One way to ignore the files.
     *
     * @param kind     what it ignores
     * @param patterns lines for the root {@code .gitignore}
     * @param subject  what to show to the user: the file name ({@link Kind#FILES} with one name), the
     *                 extension without the dot ({@link Kind#EXTENSION}) or the folder with a trailing
     *                 slash ({@link Kind#FOLDER}); for several files the number of files
     */
    public record IgnoreChoice(Kind kind, List<String> patterns, String subject) {

        public IgnoreChoice {
            Objects.requireNonNull(kind, "kind");
            patterns = List.copyOf(patterns);
            Objects.requireNonNull(subject, "subject");
        }
    }

    private IgnoreChoices() {
    }

    /**
     * The choices for {@code paths} (repository-relative, with {@code /}; a folder ends with {@code /}):
     * always their names (without the folder, so the same name is ignored in any folder), then their
     * common extension and their common folder if they have one.
     */
    public static List<IgnoreChoice> forPaths(List<String> paths) {
        if (paths.isEmpty()) {
            return List.of();
        }
        List<IgnoreChoice> choices = new ArrayList<>();
        List<String> names = paths.stream().map(IgnoreChoices::name).distinct().toList();
        choices.add(new IgnoreChoice(Kind.FILES, names.stream().map(IgnoreChoices::escape).toList(),
                names.size() == 1 ? names.get(0) : String.valueOf(names.size())));
        String extension = commonExtension(paths);
        if (extension != null) {
            choices.add(new IgnoreChoice(Kind.EXTENSION, List.of("*." + escape(extension)), extension));
        }
        String folder = commonFolder(paths);
        if (folder != null && !paths.contains(folder)) {
            choices.add(new IgnoreChoice(Kind.FOLDER, List.of("/" + escape(folder)), folder));
        }
        return choices;
    }

    /** The last part of {@code path}: the file name, or a folder name with its trailing {@code /}. */
    static String name(String path) {
        boolean folder = path.endsWith("/");
        String trimmed = folder ? path.substring(0, path.length() - 1) : path;
        return trimmed.substring(trimmed.lastIndexOf('/') + 1) + (folder ? "/" : "");
    }

    /** The extension (without dot) all files share, compared ignoring case; {@code null} if none. */
    static String commonExtension(List<String> paths) {
        String common = null;
        for (String path : paths) {
            if (path.endsWith("/")) {
                return null;
            }
            String name = path.substring(path.lastIndexOf('/') + 1);
            int dot = name.lastIndexOf('.');
            if (dot <= 0 || dot == name.length() - 1) { // ".env" is a name, not an extension
                return null;
            }
            String extension = name.substring(dot + 1);
            if (common == null) {
                common = extension;
            } else if (!common.toLowerCase(Locale.ROOT).equals(extension.toLowerCase(Locale.ROOT))) {
                return null;
            }
        }
        return common;
    }

    /** The folder (with a trailing {@code /}) directly holding all paths; {@code null} for the root. */
    static String commonFolder(List<String> paths) {
        String common = null;
        for (String path : paths) {
            String trimmed = path.endsWith("/") ? path.substring(0, path.length() - 1) : path;
            int slash = trimmed.lastIndexOf('/');
            if (slash < 0) {
                return null;
            }
            String folder = trimmed.substring(0, slash + 1);
            if (common == null) {
                common = folder;
            } else if (!common.equals(folder)) {
                return null;
            }
        }
        return common;
    }

    /** {@code path} as a literal {@code .gitignore} pattern: wildcards, a leading # or ! and trailing spaces escaped. */
    static String escape(String path) {
        StringBuilder out = new StringBuilder();
        for (int i = 0; i < path.length(); i++) {
            char c = path.charAt(i);
            if (c == '*' || c == '?' || c == '[' || c == '\\') {
                out.append('\\');
            }
            out.append(c);
        }
        if (out.length() > 0 && (out.charAt(0) == '#' || out.charAt(0) == '!')) {
            out.insert(0, '\\');
        }
        int spaces = 0;
        while (spaces < out.length() && out.charAt(out.length() - 1 - spaces) == ' ') {
            spaces++;
        }
        out.setLength(out.length() - spaces);
        out.append("\\ ".repeat(spaces)); // Git drops trailing spaces unless each is escaped
        return out.toString();
    }
}

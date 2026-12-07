package cz.wingit.core.cli;

import java.nio.file.Path;
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.function.Supplier;
import java.util.regex.Pattern;

/**
 * The {@code git} commands WinGit ran in this session, newest last, at most {@link #CAPACITY}. Kept in memory
 * only. Command lines are shown without WinGit's internal options; passwords and tokens in addresses are
 * masked; the output of {@code git credential} is not kept at all. Thread-safe; listeners are called on the
 * thread that ran the command.
 */
public final class CommandLog {

    /** Commands kept; older ones are dropped. */
    public static final int CAPACITY = 1000;
    /** Output kept per command; the rest is cut off. */
    static final int MAX_OUTPUT = 32 * 1024;
    static final String MASK = "***";

    /** Notified about every new or updated command and about {@link #clear()}. */
    public interface Listener {
        /** {@code record} was started (running) or ended (the same {@link CommandRecord#id()}). */
        void changed(CommandRecord record);

        default void cleared() {
        }
    }

    /** {@code scheme://user:password@} */
    private static final Pattern URL_PASSWORD = Pattern.compile("([a-zA-Z][a-zA-Z0-9+.-]*://[^/@\\s:]+):[^/@\\s]+@");
    /** {@code scheme://token@} with a token of GitHub or GitLab as the user name. */
    private static final Pattern URL_TOKEN = Pattern.compile(
            "([a-zA-Z][a-zA-Z0-9+.-]*://)(?:gh[pousr]_|github_pat_|glpat-)[^/@\\s]*@");

    /** Options that only change how much Git reports. */
    private static final Set<String> OUTPUT_ONLY = Set.of("-q", "--quiet", "--progress");

    private static final ThreadLocal<Boolean> AUTOMATIC = ThreadLocal.withInitial(() -> false);

    private final List<CommandRecord> records = new ArrayList<>();
    private final List<Listener> listeners = new CopyOnWriteArrayList<>();
    private long nextId = 1;

    /**
     * Runs {@code work} on this thread with the commands it starts marked as automatic (started by WinGit
     * itself, not by the user).
     */
    public static <T> T automatic(Supplier<T> work) {
        boolean before = AUTOMATIC.get();
        AUTOMATIC.set(true);
        try {
            return work.get();
        } finally {
            AUTOMATIC.set(before);
        }
    }

    public void addListener(Listener listener) {
        listeners.add(listener);
    }

    public void removeListener(Listener listener) {
        listeners.remove(listener);
    }

    /** The commands kept, oldest first. */
    public synchronized List<CommandRecord> records() {
        return List.copyOf(records);
    }

    /** Forgets all commands; running ones are not listed again when they end. */
    public void clear() {
        synchronized (this) {
            records.clear();
        }
        listeners.forEach(Listener::cleared);
    }

    /** Logs {@code git <args>} as running in {@code workDir} ({@code null}: no repository). */
    CommandRecord started(Path workDir, List<String> args) {
        CommandRecord record;
        synchronized (this) {
            record = new CommandRecord(nextId++, Instant.now(), workDir, display(args), AUTOMATIC.get(),
                    CommandRecord.State.RUNNING, -1, null, "", hidesOutput(args));
            records.add(record);
            while (records.size() > CAPACITY) {
                records.remove(0);
            }
        }
        notifyChanged(record);
        return record;
    }

    /** Replaces the running {@code record} with how it ended. */
    void finished(CommandRecord record, CommandRecord.State state, int exitCode, long startNanos, String output) {
        CommandRecord ended = record.finished(state, exitCode, Duration.ofNanos(System.nanoTime() - startNanos),
                limit(mask(output)));
        synchronized (this) {
            int index = 0;
            for (CommandRecord r : records) {
                if (r.id() == record.id()) {
                    break;
                }
                index++;
            }
            if (index == records.size()) {
                return; // cleared or dropped meanwhile
            }
            records.set(index, ended);
        }
        notifyChanged(ended);
    }

    private void notifyChanged(CommandRecord record) {
        for (Listener listener : listeners) {
            listener.changed(record);
        }
    }

    /**
     * {@code git <args>} as the user would type it: without the options WinGit adds for itself in front of
     * the command ({@code --literal-pathspecs}, {@code -c credential.*}) and without {@code -q} or
     * {@code --progress}, passwords and tokens masked.
     */
    public static String display(List<String> args) {
        List<String> shown = new ArrayList<>();
        int i = 0;
        while (i < args.size()) {
            String arg = args.get(i);
            if (arg.equals("--literal-pathspecs")) {
                i++;
            } else if (arg.equals("-c") && i + 1 < args.size()
                    && args.get(i + 1).toLowerCase(Locale.ROOT).startsWith("credential.")) {
                i += 2;
            } else {
                break;
            }
        }
        for (; i < args.size(); i++) {
            String arg = args.get(i);
            if (!OUTPUT_ONLY.contains(arg)) { // how much Git reports: makes no difference to the user
                shown.add(maskArgument(arg));
            }
        }
        return "git " + String.join(" ", shown);
    }

    private static String maskArgument(String arg) {
        int equals = arg.indexOf('=');
        if (equals > 0 && arg.substring(0, equals).toLowerCase(Locale.ROOT).endsWith("extraheader")) {
            return arg.substring(0, equals + 1) + MASK;
        }
        String masked = mask(arg);
        return masked.isEmpty() || masked.chars().anyMatch(Character::isWhitespace) ? quote(masked) : masked;
    }

    /** In double quotes, as a shell would need it; inner quotes and backslashes before them escaped. */
    private static String quote(String arg) {
        return '"' + arg.replace("\\\"", "\\\\\"").replace("\"", "\\\"") + '"';
    }

    /** {@code text} with passwords and tokens in addresses replaced by {@value #MASK}. */
    static String mask(String text) {
        if (text.indexOf("://") < 0) {
            return text;
        }
        String masked = URL_PASSWORD.matcher(text).replaceAll("$1:" + MASK + "@");
        return URL_TOKEN.matcher(masked).replaceAll("$1" + MASK + "@");
    }

    /** Whether the output of {@code git <args>} may contain a password: {@code git credential ...}. */
    static boolean hidesOutput(List<String> args) {
        return display(args).startsWith("git credential");
    }

    private static String limit(String output) {
        return output.length() <= MAX_OUTPUT ? output
                : output.substring(0, MAX_OUTPUT) + "\n… (" + (output.length() - MAX_OUTPUT) + " more characters)";
    }
}

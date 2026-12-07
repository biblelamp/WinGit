package cz.wingit.core.remote;

import java.io.FileDescriptor;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.OutputStream;
import java.nio.charset.StandardCharsets;

/**
 * {@code WinGit.exe} as the {@code GIT_ASKPASS} of Git on Windows: started by Git with
 * {@link AskPass#PASSWORD_VARIABLE} set, it prints the password WinGit put into the environment of that
 * {@code git} process, as UTF-8, and nothing else; no window opens. Its argument (Git's prompt, which
 * contains the remote URL) is never read. Being a real program, unlike a {@code .cmd} script, it is started
 * without {@code cmd.exe}, so nothing in the prompt is parsed as a command.
 */
public final class AskPassMain {

    private AskPassMain() {
    }

    /** Whether this process was started by Git for a password (and must not open WinGit's window). */
    public static boolean requested() {
        return System.getenv(AskPass.PASSWORD_VARIABLE) != null;
    }

    public static void main(String[] args) throws IOException {
        // FileDescriptor.out, not System.out: no conversion to the console code page
        try (OutputStream out = new FileOutputStream(FileDescriptor.out)) {
            write(System.getenv(AskPass.PASSWORD_VARIABLE), out);
        }
    }

    /** Writes {@code password} ({@code null}: not set, an empty line) and a line end to {@code out}. */
    static void write(String password, OutputStream out) throws IOException {
        out.write(((password == null ? "" : password) + "\n").getBytes(StandardCharsets.UTF_8));
        out.flush();
    }
}

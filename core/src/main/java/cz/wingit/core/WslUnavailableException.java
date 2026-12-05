package cz.wingit.core;

/** WSL cannot run Linux programs: {@code wsl.exe} is missing, or no Linux distribution is installed. */
public class WslUnavailableException extends GitException {

    private static final long serialVersionUID = 1L;

    public WslUnavailableException(String message) {
        super(message);
    }

    public WslUnavailableException(String message, Throwable cause) {
        super(message, cause);
    }
}

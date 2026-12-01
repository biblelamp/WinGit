package cz.wingit.core.merge;

import java.util.List;
import java.util.Objects;

/**
 * A file with a conflict, as the conflict view shows it.
 *
 * @param path      repository-relative path
 * @param inTarget  the file exists on the target ("ours") side; {@code false} if that side deleted it
 * @param inSource  the file exists on the source ("theirs") side; {@code false} if that side deleted it
 * @param onDisk    the file is in the working tree
 * @param binary    the file on disk looks binary (no text to show)
 * @param tooLarge  the file on disk is too large to show
 * @param segments  the file on disk split into common parts and conflicts, UTF-8 decoded lines without
 *                  terminators ({@link ConflictText#forDisplay}); empty if not shown
 */
public record ConflictFile(String path, boolean inTarget, boolean inSource, boolean onDisk, boolean binary,
                           boolean tooLarge, List<ConflictText.Segment> segments) {

    public ConflictFile {
        Objects.requireNonNull(path, "path");
        segments = List.copyOf(segments);
    }

    /** How many conflicts (places with conflict markers) the file still has. */
    public int conflictCount() {
        return ConflictText.conflictCount(segments);
    }
}

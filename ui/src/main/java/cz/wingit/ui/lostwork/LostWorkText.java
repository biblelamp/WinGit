package cz.wingit.ui.lostwork;

import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.time.format.FormatStyle;
import java.util.Locale;

import cz.wingit.core.reflog.LostWorkEvent;
import cz.wingit.core.reflog.LostWorkReader;
import cz.wingit.ui.Messages;

/** The texts of the lost work window: what happened, when, and how many commits are lost. */
final class LostWorkText {

    private LostWorkText() {
    }

    /** What happened, in plain words, e.g. "Branch main moved to HEAD~2 (reset)". */
    static String event(LostWorkEvent event) {
        String branch = event.branch() == null ? Messages.get("lostWork.detached") : event.branch();
        switch (event.kind()) {
            case COMMIT:
                return Messages.format("lostWork.event.commit", branch, event.text());
            case AMEND:
                return Messages.format("lostWork.event.amend", branch, event.text());
            case RESET:
                return Messages.format("lostWork.event.reset", branch, shortTarget(event.target()));
            case SWITCH:
                return Messages.format("lostWork.event.switch", shortTarget(event.from()),
                        shortTarget(event.target()));
            case MERGE:
                return Messages.format("lostWork.event.merge", branch, event.target());
            case PULL:
                return Messages.format("lostWork.event.pull", branch);
            case REBASE:
                return Messages.format("lostWork.event.rebase", branch);
            case CHERRY_PICK:
                return Messages.format("lostWork.event.cherryPick", branch, event.text());
            case REVERT:
                return Messages.format("lostWork.event.revert", branch, event.text());
            case FORCE_PUSH:
                return Messages.format("lostWork.event.forcePush", branch);
            case REMOTE_REWRITTEN:
                return Messages.format("lostWork.event.remoteRewritten", branch);
            case OTHER:
            default:
                return Messages.format("lostWork.event.other", branch, event.text());
        }
    }

    /** The event with the number of lost commits after it, if any. */
    static String eventWithLost(LostWorkEvent event) {
        return event.lost() ? Messages.format("lostWork.lost", event(event), count(event.lostCommits()))
                : event(event);
    }

    /** A count of lost commits; the highest counted number shows as "100+". */
    static String count(int commits) {
        return commits >= LostWorkReader.MAX_COUNTED ? commits + "+" : Integer.toString(commits);
    }

    /** "today, 14:32", "yesterday, 18:03" or the date and time. */
    static String when(Instant time, ZoneId zone, Instant now) {
        LocalDate day = time.atZone(zone).toLocalDate();
        LocalDate today = now.atZone(zone).toLocalDate();
        Locale locale = Locale.getDefault(Locale.Category.FORMAT);
        String clock = DateTimeFormatter.ofLocalizedTime(FormatStyle.SHORT).withLocale(locale).withZone(zone)
                .format(time);
        if (day.equals(today)) {
            return Messages.format("lostWork.today", clock);
        }
        if (day.equals(today.minusDays(1))) {
            return Messages.format("lostWork.yesterday", clock);
        }
        return DateTimeFormatter.ofLocalizedDateTime(FormatStyle.MEDIUM, FormatStyle.SHORT).withLocale(locale)
                .withZone(zone).format(time);
    }

    /** The state before the event: short id and the first line of the message. */
    static String before(LostWorkEvent event) {
        return event.beforeShortId() + "  " + event.beforeSubject();
    }

    /** A commit id Git wrote in full is shortened; branch names and {@code HEAD~2} stay. */
    static String shortTarget(String target) {
        if (target == null) {
            return "?";
        }
        return target.matches("[0-9a-f]{40,64}") ? target.substring(0, 7) : target;
    }
}

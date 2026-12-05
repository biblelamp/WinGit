package cz.wingit.ui.lostwork;

import cz.wingit.core.reflog.BranchMove;
import cz.wingit.core.reflog.LostWorkEvent;
import cz.wingit.ui.Messages;

/** The question before the checked-out branch is moved back to the commit before an event. */
final class MoveText {

    private MoveText() {
    }

    static String confirmation(BranchMove move, LostWorkEvent event) {
        StringBuilder text = new StringBuilder(Messages.format("lostWork.move.question", move.branch(),
                event.beforeShortId(), event.beforeSubject()));
        text.append("\n");
        if (move.coming() > 0) {
            text.append("\n").append(Messages.format("lostWork.move.coming", LostWorkText.count(move.coming())));
        }
        if (move.leaving() > 0) {
            text.append("\n").append(Messages.format("lostWork.move.leaving", LostWorkText.count(move.leaving())));
            if (move.pushed()) {
                text.append("\n").append(Messages.get("lostWork.move.pushed"));
            }
        }
        text.append("\n\n").append(Messages.get("lostWork.move.keep"));
        return text.toString();
    }
}

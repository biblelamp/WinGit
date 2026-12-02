package cz.wingit.ui.settings;

import java.util.Optional;

import javax.swing.JComponent;

/**
 * One section of the Settings dialog, listed on its left. A page shows the saved values when created and,
 * on OK, puts the values chosen on it into the settings. A new setting is a new field on a page, or a
 * new page; the dialog itself does not change.
 */
interface SettingsPage {

    /** The name in the list of sections. */
    String title();

    /** What is shown to the right of the list. */
    JComponent content();

    /** {@code chosen} with this page's part replaced by what is chosen on it. Called on OK. */
    Preferences applyTo(Preferences chosen);

    /** Whether OK may close the dialog (e.g. the chosen Git program runs). */
    default boolean acceptable() {
        return true;
    }

    /** Takes in values typed but not confirmed yet (e.g. in a spinner). Called first on OK. */
    default void commitEdits() {
        // nothing typed to confirm
    }

    /**
     * What has to be written elsewhere (e.g. the global Git configuration) before the dialog closes; run
     * off the EDT on OK. Empty if nothing changed there.
     */
    default Optional<Runnable> backgroundWrite() {
        return Optional.empty();
    }
}

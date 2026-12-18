package cz.wingit.ui.common;

import static org.assertj.core.api.Assertions.assertThat;

import java.awt.Component;
import java.awt.Container;
import java.awt.Graphics2D;
import java.awt.image.BufferedImage;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.atomic.AtomicReference;

import javax.swing.JButton;
import javax.swing.JLabel;
import javax.swing.SwingUtilities;

import org.junit.jupiter.api.Test;

import com.formdev.flatlaf.extras.FlatSVGIcon;

import cz.wingit.ui.Messages;
import cz.wingit.ui.Theme;

class WillRunLineTest {

    @Test
    void commandsAreShownInTheNormalTextColourUnderTheCaption() throws Exception {
        AtomicReference<List<JLabel>> labels = new AtomicReference<>();
        Theme.install(Theme.Mode.LIGHT);
        SwingUtilities.invokeAndWait(() -> {
            WillRunLine line = new WillRunLine(List.of("git fetch origin", "git merge origin/main"));
            List<JLabel> found = new ArrayList<>();
            collect(line, found);
            labels.set(found);
        });
        List<JLabel> found = labels.get();
        assertThat(found).extracting(JLabel::getText)
                .containsExactly(Messages.get("common.willRun"), "git fetch origin", "git merge origin/main");
        assertThat(found.get(1).getParent().getComponents()).anySatisfy(child ->
                assertThat(child).isInstanceOf(JButton.class)
                        .extracting(b -> ((JButton) b).getToolTipText())
                        .isEqualTo(Messages.get("common.willRun.copy")));
        JLabel caption = found.get(0);
        assertThat(caption.getIcon()).as("the Git logo").isNotNull();
        JLabel command = found.get(1);
        assertThat(command.getParent()).isNotSameAs(caption.getParent());
        assertThat(command.getForeground()).isNotEqualTo(caption.getForeground());
    }

    @Test
    void gitLogoIsDrawn() {
        Theme.install(Theme.Mode.LIGHT);
        FlatSVGIcon logo = Icons.git();
        assertThat(logo.hasFound()).isTrue();
        BufferedImage image = new BufferedImage(logo.getIconWidth(), logo.getIconHeight(), BufferedImage.TYPE_INT_ARGB);
        Graphics2D g = image.createGraphics();
        logo.paintIcon(null, g, 0, 0);
        g.dispose();
        int center = image.getRGB(image.getWidth() / 2, image.getHeight() / 2 - 2);
        int opaque = 0;
        for (int x = 0; x < image.getWidth(); x++) {
            for (int y = 0; y < image.getHeight(); y++) {
                if ((image.getRGB(x, y) >>> 24) > 200) {
                    opaque++;
                }
            }
        }
        assertThat(opaque).as("painted pixels").isGreaterThan(image.getWidth() * image.getHeight() / 4);
        assertThat(center).isNotZero();
    }

    @Test
    void shortCommandStaysOnOneLine() {
        assertThat(WillRunLine.wrap("git fetch origin", 40, String::length)).containsExactly("git fetch origin");
    }

    @Test
    void longCommandWrapsBetweenWordsWithIndentedContinuation() {
        String command = "git restore --source=HEAD --staged --worktree -- docs/a.txt docs/b.txt";
        List<String> lines = WillRunLine.wrap(command, 30, String::length);
        assertThat(lines).containsExactly(
                "git restore --source=HEAD",
                "    --staged --worktree --",
                "    docs/a.txt docs/b.txt");
        assertThat(lines).allSatisfy(line -> assertThat(line.length()).isLessThanOrEqualTo(30));
        assertThat(String.join(" ", lines).replaceAll(" +", " ")).isEqualTo(command);
    }

    @Test
    void wordLongerThanALineIsBrokenInside() {
        String path = "a".repeat(50);
        List<String> lines = WillRunLine.wrap("git add -- " + path, 20, String::length);
        assertThat(lines).allSatisfy(line -> assertThat(line.length()).isLessThanOrEqualTo(20));
        assertThat(String.join("", lines).replace(" ", "")).isEqualTo("gitadd--" + path);
    }

    private static void collect(Container container, List<JLabel> labels) {
        for (Component child : container.getComponents()) {
            if (child instanceof JLabel) {
                labels.add((JLabel) child);
            } else if (child instanceof Container) {
                collect((Container) child, labels);
            }
        }
    }
}

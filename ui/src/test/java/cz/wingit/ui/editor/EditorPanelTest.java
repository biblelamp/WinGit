package cz.wingit.ui.editor;

import static org.assertj.core.api.Assertions.assertThat;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;

import javax.swing.JMenu;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import cz.wingit.core.text.TextDocument;
import cz.wingit.ui.Messages;

class EditorPanelTest {

    @TempDir
    Path dir;

    private int dirtyChanges;

    private EditorPanel open(Path file) throws Exception {
        return new EditorPanel(file, TextDocument.read(file), Files.getLastModifiedTime(file), () -> { },
                () -> dirtyChanges++);
    }

    @Test
    void showsTheTextAndSavesItWithTheEndingsOfTheFile() throws Exception {
        Path file = dir.resolve("notes.txt");
        Files.write(file, "one\r\ntwo\r\n".getBytes(StandardCharsets.UTF_8));
        EditorPanel panel = open(file);

        assertThat(panel.textArea().getText()).isEqualTo("one\ntwo\n");
        assertThat(panel.isDirty()).isFalse();
        assertThat(panel.textArea().canUndo()).isFalse(); // loading is not an edit
        assertThat(panel.statusText()).contains("1", Messages.get("editor.status.endings.CRLF"), "UTF-8");
        assertThat(panel.title()).doesNotStartWith("*").contains("notes.txt");

        panel.textArea().insert("zero\n", 0);
        assertThat(panel.isDirty()).isTrue();
        assertThat(panel.hasUnsavedChanges()).isTrue();
        assertThat(panel.title()).startsWith("*");
        assertThat(dirtyChanges).isEqualTo(1);

        assertThat(panel.save()).isTrue();
        assertThat(Files.readString(file, StandardCharsets.UTF_8)).isEqualTo("zero\r\none\r\ntwo\r\n");
        assertThat(panel.isDirty()).isFalse();
        assertThat(panel.askToClose()).isTrue(); // nothing to ask about
    }

    @Test
    void anEditUndoneIsNoUnsavedChange() throws Exception {
        Path file = dir.resolve("a.java");
        Files.writeString(file, "class A {}\n", StandardCharsets.UTF_8);
        EditorPanel panel = open(file);

        panel.textArea().insert("x", 0);
        panel.textArea().undoLastAction();
        assertThat(panel.hasUnsavedChanges()).isFalse();
        assertThat(panel.askToClose()).isTrue();
        assertThat(panel.textArea().getSyntaxEditingStyle()).isEqualTo("text/java");
    }

    @Test
    void searchMarksAllMatchesAndCountsThem() throws Exception {
        Path file = dir.resolve("words.txt");
        Files.writeString(file, "Apple apple\nAPPLE pear\n", StandardCharsets.UTF_8);
        EditorPanel panel = open(file);

        panel.searchBar().open();
        panel.searchBar().field().setText("apple");
        assertThat(panel.searchBar().countText()).isEqualTo(Messages.format("diff.search.count", 3));
        panel.searchBar().find(true);
        assertThat(panel.textArea().getSelectedText()).isEqualToIgnoringCase("apple");

        panel.searchBar().field().setText("plum");
        assertThat(panel.searchBar().countText()).isEqualTo(Messages.get("diff.search.none"));
    }

    @Test
    void menusOfferSaveAndEditing() throws Exception {
        Path file = dir.resolve("b.txt");
        Files.writeString(file, "b", StandardCharsets.UTF_8);
        EditorPanel panel = open(file);

        JMenu fileMenu = panel.menuBar().getMenu(0);
        JMenu editMenu = panel.menuBar().getMenu(1);
        assertThat(fileMenu.getItem(0).getText()).isEqualTo(Messages.get("editor.save"));
        assertThat(fileMenu.getItem(0).getAccelerator()).isNotNull();
        assertThat(editMenu.getItem(0).getText()).isEqualTo(Messages.get("editor.undo"));
        assertThat(panel.statusText()).contains(Messages.get("editor.status.endings.NONE"));
    }
}

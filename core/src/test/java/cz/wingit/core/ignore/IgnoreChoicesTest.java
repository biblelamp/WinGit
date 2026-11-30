package cz.wingit.core.ignore;

import static org.assertj.core.api.Assertions.assertThat;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import cz.wingit.core.cli.GitCli;
import cz.wingit.core.ignore.IgnoreChoices.IgnoreChoice;
import cz.wingit.core.ignore.IgnoreChoices.Kind;

class IgnoreChoicesTest {

    @TempDir
    Path tempDir;

    @Test
    void oneFileInAFolderOffersFileExtensionAndFolder() {
        assertThat(IgnoreChoices.forPaths(List.of("build/out/app.log"))).containsExactly(
                new IgnoreChoice(Kind.FILES, List.of("app.log"), "app.log"),
                new IgnoreChoice(Kind.EXTENSION, List.of("*.log"), "log"),
                new IgnoreChoice(Kind.FOLDER, List.of("/build/out/"), "build/out/"));
    }

    @Test
    void severalFilesOfferOnlyWhatTheyShare() {
        assertThat(IgnoreChoices.forPaths(List.of("a.log", "logs/b.LOG"))).containsExactly(
                new IgnoreChoice(Kind.FILES, List.of("a.log", "b.LOG"), "2"),
                new IgnoreChoice(Kind.EXTENSION, List.of("*.log"), "log"));
        assertThat(IgnoreChoices.forPaths(List.of("x/a.txt", "x/b.md"))).extracting(IgnoreChoice::kind)
                .containsExactly(Kind.FILES, Kind.FOLDER);
        assertThat(IgnoreChoices.forPaths(List.of(".env"))).extracting(IgnoreChoice::kind)
                .containsExactly(Kind.FILES);
        assertThat(IgnoreChoices.forPaths(List.of())).isEmpty();
    }

    @Test
    void specialCharactersAreEscaped() {
        assertThat(IgnoreChoices.escape("a[1]*.txt")).isEqualTo("a\\[1]\\*.txt");
        assertThat(IgnoreChoices.escape("#notes")).isEqualTo("\\#notes");
        assertThat(IgnoreChoices.escape("name  ")).isEqualTo("name\\ \\ ");
    }

    @Test
    void appendsMissingPatternsKeepingLineEndings() throws Exception {
        Path file = tempDir.resolve(".gitignore");
        Files.writeString(file, "target/\r\n*.log", StandardCharsets.UTF_8);

        assertThat(GitIgnoreFile.append(file, List.of("*.log", "/notes.txt"))).containsExactly("/notes.txt");

        assertThat(Files.readString(file)).isEqualTo("target/\r\n*.log\r\n/notes.txt\r\n");
        assertThat(GitIgnoreFile.append(file, List.of("/notes.txt"))).isEmpty();
    }

    @Test
    void gitIgnoresExactlyTheChosenFiles() throws Exception {
        GitCli cli = new GitCli();
        Path repo = Files.createDirectory(tempDir.resolve("repo"));
        cli.run(repo, List.of("init", "-q"));
        Files.createDirectories(repo.resolve("dir"));
        Files.createDirectories(repo.resolve("other"));
        for (String name : List.of("dir/a[1].txt", "dir/a1.txt", "#hash", "other/a[1].txt")) {
            Files.writeString(repo.resolve(name), "x");
        }
        List<String> patterns = new java.util.ArrayList<>();
        for (String name : List.of("dir/a[1].txt", "#hash")) {
            patterns.addAll(IgnoreChoices.forPaths(List.of(name)).get(0).patterns());
        }
        GitIgnoreFile.append(repo.resolve(".gitignore"), patterns);

        String untracked = cli.run(repo, List.of("ls-files", "--others", "--exclude-standard")).stdout();
        // the name counts in every folder; a1.txt is not matched by the escaped [1]
        assertThat(untracked.lines()).containsExactlyInAnyOrder(".gitignore", "dir/a1.txt");
    }

    @Test
    void createsTheFileIfMissing() throws Exception {
        Path file = tempDir.resolve(".gitignore");

        GitIgnoreFile.append(file, List.of("/a.txt"));

        assertThat(Files.readString(file).strip()).isEqualTo("/a.txt");
    }
}

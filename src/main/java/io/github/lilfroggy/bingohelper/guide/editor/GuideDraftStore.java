package io.github.lilfroggy.bingohelper.guide.editor;

import io.github.lilfroggy.bingohelper.guide.GuideValidator;
import java.io.IOException;
import java.nio.file.AtomicMoveNotSupportedException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import java.util.regex.Pattern;

public final class GuideDraftStore {
    public static final Path DRAFT_DIRECTORY = Path.of("config", "bingohelper", "guides", "drafts");
    private static final Pattern SAFE_NAME = Pattern.compile("[a-z0-9][a-z0-9._-]{0,79}");

    private GuideDraftStore() {}

    public static List<Path> list() throws IOException {
        Files.createDirectories(DRAFT_DIRECTORY);
        try (var files = Files.list(DRAFT_DIRECTORY)) {
            return files.filter(Files::isRegularFile)
                .filter(path -> path.getFileName().toString().endsWith(".json"))
                .sorted(Comparator.comparing(path -> path.getFileName().toString()))
                .toList();
        }
    }

    public static GuideDraft load(Path file) throws IOException {
        Path safe = resolve(file.getFileName().toString());
        return GuideDraft.parse(Files.readString(safe));
    }

    public static Path save(String fileName, GuideDraft draft) throws IOException {
        Path target = resolve(fileName);
        Files.createDirectories(DRAFT_DIRECTORY);
        Path temporary = Files.createTempFile(DRAFT_DIRECTORY, ".draft-", ".tmp");
        try {
            Files.writeString(temporary, draft.toJson());
            try {
                Files.move(temporary, target, StandardCopyOption.ATOMIC_MOVE, StandardCopyOption.REPLACE_EXISTING);
            } catch (AtomicMoveNotSupportedException ignored) {
                Files.move(temporary, target, StandardCopyOption.REPLACE_EXISTING);
            }
        } finally {
            Files.deleteIfExists(temporary);
        }
        return target;
    }

    public static void delete(String fileName) throws IOException {
        Files.deleteIfExists(resolve(fileName));
    }

    public static Path resolve(String fileName) {
        String base = fileName.endsWith(".json") ? fileName.substring(0, fileName.length() - 5) : fileName;
        String safe = base.toLowerCase(Locale.ROOT);
        if (!SAFE_NAME.matcher(safe).matches()) {
            throw new IllegalArgumentException("Use a filename with letters, numbers, dots, dashes, or underscores.");
        }
        Path directory = DRAFT_DIRECTORY.toAbsolutePath().normalize();
        Path result = directory.resolve(safe + ".json").normalize();
        if (!result.getParent().equals(directory)) {
            throw new IllegalArgumentException("Draft filename is outside the drafts folder.");
        }
        return result;
    }

    public static List<String> validate(String guide) {
        return GuideValidator.validateGuide(guide);
    }

    public static List<String> validationErrors(String guide) {
        if (guide == null || guide.isBlank()) return List.of("Guide content is empty.");
        return GuideValidator.validateGuide(guide);
    }
}

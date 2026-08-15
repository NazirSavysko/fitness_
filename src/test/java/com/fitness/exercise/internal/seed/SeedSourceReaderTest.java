package com.fitness.exercise.internal.seed;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.nio.file.Files;
import java.nio.file.Path;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class SeedSourceReaderTest {

    private final SeedSourceReader reader = new SeedSourceReader();

    @TempDir
    Path temporaryDirectory;

    @Test
    void readsLocalResourcesAndResolvesImagesInsideBase() throws Exception {
        Path source = temporaryDirectory.resolve("exercises.json");
        Files.writeString(source, "[]");
        Path imageBase = Files.createDirectories(temporaryDirectory.resolve("images"));
        Path image = Files.createDirectories(imageBase.resolve("sample")).resolve("0.jpg");
        Files.writeString(image, "image-fixture");

        SeedPayload json = reader.read(source.toString(), 100);
        String resolvedImage = reader.resolveImage(imageBase.toString(), "sample/0.jpg");
        SeedPayload imagePayload = reader.read(resolvedImage, 100);

        assertThat(new String(json.content(), java.nio.charset.StandardCharsets.UTF_8)).isEqualTo("[]");
        assertThat(json.contentType()).isEqualTo("application/json");
        assertThat(imagePayload.contentType()).isEqualTo("image/jpeg");
    }

    @Test
    void rejectsTraversalAndOversizedResources() throws Exception {
        Path imageBase = Files.createDirectories(temporaryDirectory.resolve("images"));
        Path source = temporaryDirectory.resolve("large.json");
        Files.writeString(source, "123456");

        assertThatThrownBy(() -> reader.resolveImage(imageBase.toString(), "../secret.jpg"))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("escapes");
        assertThatThrownBy(() -> reader.read(source.toString(), 3))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("exceeds byte limit");
    }
}

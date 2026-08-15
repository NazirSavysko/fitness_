package com.fitness.infrastructure;

import static org.assertj.core.api.Assertions.assertThat;

import java.nio.file.Files;
import java.nio.file.Path;
import java.security.MessageDigest;
import java.util.HexFormat;
import org.junit.jupiter.api.Test;

class Step2DocumentationIntegrityTest {

    private static final String ORIGINAL_PROMPT_SHA256 =
            "ee07eb97cc95c6377aa019c29f242ebbd2751c4808f2d15e02abcce1d22210a5";

    @Test
    void step2PromptIsPreservedByteForByteUnderItsOriginalFilename() throws Exception {
        Path prompt = Path.of("docs", "41-agent-prompt-step-2.md");

        byte[] digest = MessageDigest.getInstance("SHA-256").digest(Files.readAllBytes(prompt));

        assertThat(HexFormat.of().formatHex(digest)).isEqualTo(ORIGINAL_PROMPT_SHA256);
    }
}

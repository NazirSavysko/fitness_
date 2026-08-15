package com.fitness.exercise.web.validation;

import static org.assertj.core.api.Assertions.assertThat;

import com.fitness.exercise.internal.video.VideoUrlResolver;
import com.fitness.exercise.internal.video.VimeoUrlParser;
import com.fitness.exercise.internal.video.YouTubeUrlParser;
import com.fitness.shared.validation.NoDuplicateIds;
import com.fitness.shared.validation.SafeRichText;
import jakarta.validation.Validation;
import jakarta.validation.Validator;
import jakarta.validation.constraints.NotNull;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import org.junit.jupiter.api.Test;

class BasicExerciseValidatorsTest {

    private final Validator validator = Validation.buildDefaultValidatorFactory().getValidator();
    private final InstructionalVideoUrlValidator urlValidator = new InstructionalVideoUrlValidator(
            new VideoUrlResolver(List.of(new YouTubeUrlParser(), new VimeoUrlParser()))
    );

    @Test
    void exerciseNameValidationNormalizesWhitespaceButRejectsControlsAndBadLength() {
        ValidExerciseNameValidator nameValidator = new ValidExerciseNameValidator();

        assertThat(nameValidator.isValid("  Romanian   deadlift  ", null)).isTrue();
        assertThat(ValidExerciseNameValidator.normalize("  Romanian\u00a0  deadlift  "))
                .isEqualTo("Romanian deadlift");
        assertThat(nameValidator.isValid("A", null)).isFalse();
        assertThat(nameValidator.isValid("Pull\ndown", null)).isFalse();
        assertThat(nameValidator.isValid("x".repeat(121), null)).isFalse();
    }

    @Test
    void instructionalUrlValidatorUsesTheProductionResolver() {
        assertThat(urlValidator.isValid("https://youtu.be/ABCdef12345?t=30", null)).isTrue();
        assertThat(urlValidator.isValid("https://youtu.be.evil.example/ABCdef12345", null)).isFalse();
        assertThat(urlValidator.isValid(null, null)).isTrue();
    }

    @Test
    void reusableCollectionAndTextConstraintsRejectDuplicatesAndMarkup() {
        UUID id = UUID.randomUUID();

        assertThat(validator.validate(new SharedConstraintFixture("Use **controlled** motion", List.of(id))))
                .isEmpty();
        assertThat(validator.validate(new SharedConstraintFixture("<b>Unsafe</b>", List.of(id, id))))
                .extracting(violation -> violation.getPropertyPath().toString())
                .containsExactlyInAnyOrder("text", "ids");
        assertThat(validator.validate(new SharedConstraintFixture("javascript:alert(1)", List.of(id))))
                .hasSize(1);
        assertThat(validator.validate(new SharedConstraintFixture("x".repeat(101), List.of(id))))
                .hasSize(1);
    }

    @Test
    void startOffsetViolationTargetsTheOffendingNestedProperty() {
        Set<String> negativePaths = validator.validate(new VideoFixture("https://vimeo.com/123456789", -1))
                .stream()
                .map(violation -> violation.getPropertyPath().toString())
                .collect(java.util.stream.Collectors.toSet());
        Set<String> missingUrlPaths = validator.validate(new VideoFixture(null, 5))
                .stream()
                .map(violation -> violation.getPropertyPath().toString())
                .collect(java.util.stream.Collectors.toSet());

        assertThat(negativePaths).containsExactly("startSeconds");
        assertThat(missingUrlPaths).containsExactly("url");
    }

    private record SharedConstraintFixture(
            @SafeRichText(max = 100) String text,
            @NoDuplicateIds List<@NotNull UUID> ids
    ) {
    }

    @StartOffsetWithinVideo
    private record VideoFixture(String url, Integer startSeconds) implements VideoLinkInput {
    }
}

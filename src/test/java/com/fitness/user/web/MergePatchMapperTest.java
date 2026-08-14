package com.fitness.user.web;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.util.UUID;

import org.junit.jupiter.api.Test;
import tools.jackson.databind.json.JsonMapper;
import tools.jackson.databind.node.ObjectNode;

import com.fitness.shared.error.ApiException;
import com.fitness.shared.error.ErrorCode;
import com.fitness.user.internal.domain.Gender;
import com.fitness.user.internal.domain.WeightUnit;
import com.fitness.user.internal.service.ProfilePatch;
import com.fitness.user.internal.service.SettingsPatch;
import com.fitness.user.internal.service.TrainerProfilePatch;

class MergePatchMapperTest {

    private final JsonMapper json = JsonMapper.builder().build();

    @Test
    void profile_absentAndExplicitNull_preservesThreePatchStates() {
        ObjectNode document = json.createObjectNode();
        document.putNull("firstName");
        document.putNull("gender");
        document.put("heightCm", 181.5);

        ProfilePatch patch = MergePatchMapper.profile(document);

        assertThat(patch.firstName().present()).isTrue();
        assertThat(patch.firstName().value()).isNull();
        assertThat(patch.lastName().present()).isFalse();
        assertThat(patch.gender().value()).isEqualTo(Gender.UNSPECIFIED);
        assertThat(patch.heightCm().value()).isEqualByComparingTo("181.5");
    }

    @Test
    void settings_requiredFieldExplicitNull_rejectsDocument() {
        ObjectNode document = json.createObjectNode();
        document.putNull("language");

        assertThatThrownBy(() -> MergePatchMapper.settings(document))
                .isInstanceOf(ApiException.class)
                .satisfies(error -> assertThat(((ApiException) error).code())
                        .isEqualTo(ErrorCode.VALIDATION_FAILED));
    }

    @Test
    void settings_valueAndAbsentField_mapsWithoutInventingDefaults() {
        ObjectNode document = json.createObjectNode();
        document.put("weightUnit", "LB");

        SettingsPatch patch = MergePatchMapper.settings(document);

        assertThat(patch.weightUnit().value()).isEqualTo(WeightUnit.LB);
        assertThat(patch.language().present()).isFalse();
        assertThat(patch.restTimerVibrate().present()).isFalse();
    }

    @Test
    void trainer_arrays_replaceWholeCollection_andEmptyArrayClearsIt() {
        UUID specializationId = UUID.fromString("48df484f-43a4-469f-a4fc-499d76dc6305");
        ObjectNode document = json.createObjectNode();
        document.putArray("specializationIds").add(specializationId.toString());
        document.putArray("links");

        TrainerProfilePatch patch = MergePatchMapper.trainer(document);

        assertThat(patch.specializationIds().value()).containsExactly(specializationId);
        assertThat(patch.links().present()).isTrue();
        assertThat(patch.links().value()).isNull();
    }

    @Test
    void profile_unknownOrImmutableField_rejectsDocumentWithStableCode() {
        ObjectNode document = json.createObjectNode();
        document.put("version", 4);

        assertThatThrownBy(() -> MergePatchMapper.profile(document))
                .isInstanceOf(ApiException.class)
                .satisfies(error -> assertThat(((ApiException) error).code())
                        .isEqualTo(ErrorCode.UNKNOWN_FIELD));
    }
}

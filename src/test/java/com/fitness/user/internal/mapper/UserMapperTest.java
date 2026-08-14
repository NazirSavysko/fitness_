package com.fitness.user.internal.mapper;

import static org.assertj.core.api.Assertions.assertThat;

import com.fitness.user.internal.domain.Gender;
import com.fitness.user.internal.domain.UserProfile;
import java.time.Instant;
import java.util.UUID;
import org.junit.jupiter.api.Test;

class UserMapperTest {

    private static final Instant NOW = Instant.parse("2026-08-14T12:00:00Z");

    @Test
    void leavesDisplayNameNullWhenBothNamesAreAbsent() {
        UserProfile profile = new UserProfile(UUID.randomUUID(), NOW);

        assertThat(UserMapper.toUserSummary(profile).displayName()).isNull();
    }

    @Test
    void joinsOnlyTheNamesThatArePresent() {
        UserProfile profile = new UserProfile(UUID.randomUUID(), NOW);
        profile.updateProfile(
                "Ada", "Lovelace", null, Gender.UNSPECIFIED,
                null, null, null, null, NOW
        );

        assertThat(UserMapper.toUserSummary(profile).displayName()).isEqualTo("Ada Lovelace");
    }
}

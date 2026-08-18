package com.fitness.infrastructure;

import static org.assertj.core.api.Assertions.assertThat;

import com.fitness.auth.api.ApplicationRole;
import com.fitness.auth.api.CurrentUser;
import com.fitness.auth.api.CurrentUserProvider;
import com.fitness.user.internal.service.TrainerDirectoryEntry;
import com.fitness.user.internal.service.TrainerSearchQuery;
import com.fitness.user.internal.service.TrainerService;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.testcontainers.service.connection.ServiceConnection;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.testcontainers.containers.PostgreSQLContainer;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;

/**
 * The trainer directory of docs/09 §9.1.
 *
 * <p>Worth an integration test rather than a mocked one because every part of it that can be wrong is
 * in the query: which trainers are visible, how a typed name is matched, and whether paging is
 * stable. None of that is exercised by mocking the repository.
 *
 * <p>Requires Docker; skipped without it.
 */
@SpringBootTest
@ActiveProfiles("test")
@Testcontainers(disabledWithoutDocker = true)
@DisplayName("Finding a trainer to work with")
class TrainerDirectoryIntegrationTest {

    private static final UUID STRENGTH = UUID.fromString("10000000-0000-4000-8000-000000000001");
    private static final UUID REHABILITATION = UUID.fromString("10000000-0000-4000-8000-000000000002");

    @Container
    @ServiceConnection
    static PostgreSQLContainer<?> postgres = new PostgreSQLContainer<>("postgres:17-alpine");

    @MockitoBean
    CurrentUserProvider currentUsers;

    @Autowired
    TrainerService trainers;
    @Autowired
    JdbcTemplate jdbc;

    private UUID open;
    private UUID closed;
    private UUID rehab;

    @BeforeEach
    void setUp() {
        jdbc.update("DELETE FROM user_data.trainer_profile");
        jdbc.update("DELETE FROM user_data.user_profile");
        org.mockito.Mockito.when(currentUsers.requireCurrentUser()).thenReturn(new CurrentUser(
                UUID.randomUUID(), "client@fitness.test", true, Set.of(ApplicationRole.USER)));

        open = seedTrainer("Anna", "Kovalenko", true, STRENGTH);
        closed = seedTrainer("Borys", "Shevchuk", false, STRENGTH);
        rehab = seedTrainer("Chris", "Andersen", true, REHABILITATION);
    }

    /** docs/03 §3.4: a trainer who has switched off new clients is not shown in search. */
    @Test
    void showsOnlyTrainersOpenToNewClientsByDefault() {
        Page<TrainerDirectoryEntry> page = search(TrainerSearchQuery.of(null, null, true));

        assertThat(page.getContent()).extracting(TrainerDirectoryEntry::userId)
                .containsExactlyInAnyOrder(open, rehab)
                .doesNotContain(closed);
    }

    @Test
    void canBeAskedForClosedTrainersToo() {
        Page<TrainerDirectoryEntry> page = search(TrainerSearchQuery.of(null, null, false));

        assertThat(page.getContent()).extracting(TrainerDirectoryEntry::userId)
                .contains(open, closed, rehab);
    }

    @Test
    void searchesByEitherPartOfTheNameCaseInsensitively() {
        assertThat(search(TrainerSearchQuery.of("kova", null, true)).getContent())
                .extracting(TrainerDirectoryEntry::userId).containsExactly(open);
        assertThat(search(TrainerSearchQuery.of("ANNA", null, true)).getContent())
                .extracting(TrainerDirectoryEntry::userId).containsExactly(open);
    }

    /** A person typing a wildcard into a search box must not change what the query means. */
    @Test
    void treatsWildcardsInTheSearchTermAsLiteralText() {
        assertThat(search(TrainerSearchQuery.of("%", null, true)).getContent()).isEmpty();
        assertThat(search(TrainerSearchQuery.of("_", null, true)).getContent()).isEmpty();
    }

    @Test
    void filtersBySpecialisation() {
        assertThat(search(TrainerSearchQuery.of(null, List.of(REHABILITATION), true)).getContent())
                .extracting(TrainerDirectoryEntry::userId).containsExactly(rehab);
    }

    @Test
    void carriesTheSpecialisationsOfEachTrainer() {
        TrainerDirectoryEntry entry = search(TrainerSearchQuery.of("kova", null, true))
                .getContent().getFirst();

        assertThat(entry.displayName()).isEqualTo("Anna Kovalenko");
        assertThat(entry.specializations()).extracting(spec -> spec.id()).containsExactly(STRENGTH);
    }

    /** Ordered by name, so a second page does not repeat or skip what the first one showed. */
    @Test
    void pagesInAStableOrder() {
        Page<TrainerDirectoryEntry> first = search(TrainerSearchQuery.of(null, null, true), 0, 1);
        Page<TrainerDirectoryEntry> second = search(TrainerSearchQuery.of(null, null, true), 1, 1);

        assertThat(first.getTotalElements()).isEqualTo(2);
        assertThat(first.getContent()).extracting(TrainerDirectoryEntry::userId).containsExactly(rehab);
        assertThat(second.getContent()).extracting(TrainerDirectoryEntry::userId).containsExactly(open);
    }

    @Test
    void returnsAnEmptyPageRatherThanFailingWhenNothingMatches() {
        Page<TrainerDirectoryEntry> page = search(TrainerSearchQuery.of("nobody-by-this-name", null, true));

        assertThat(page.getContent()).isEmpty();
        assertThat(page.getTotalElements()).isZero();
    }

    private Page<TrainerDirectoryEntry> search(TrainerSearchQuery query) {
        return search(query, 0, 20);
    }

    private Page<TrainerDirectoryEntry> search(TrainerSearchQuery query, int page, int size) {
        return trainers.searchTrainers(query, PageRequest.of(page, size));
    }

    private UUID seedTrainer(String first, String last, boolean accepting, UUID specialization) {
        UUID userId = UUID.randomUUID();
        jdbc.update("""
                INSERT INTO user_data.user_profile (id, first_name, last_name, gender, created_at, updated_at)
                VALUES (?, ?, ?, 'UNSPECIFIED', now(), now())
                """, userId, first, last);
        jdbc.update("""
                INSERT INTO user_data.trainer_profile (user_id, accepting_clients, created_at, updated_at)
                VALUES (?, ?, now(), now())
                """, userId, accepting);
        jdbc.update("""
                INSERT INTO user_data.trainer_profile_specialization (trainer_user_id, specialization_id)
                VALUES (?, ?)
                """, userId, specialization);
        return userId;
    }
}

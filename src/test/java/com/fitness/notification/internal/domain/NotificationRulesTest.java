package com.fitness.notification.internal.domain;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.Duration;
import java.util.Set;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;

/** docs/12 §12.1 and §12.2: which notifications can be switched off, and which cannot. */
class NotificationRulesTest {

    @Test
    @DisplayName("The five rows docs/12 §12.1 marks 'Отключаемое: нет' are exactly the security ones")
    void securityTypesAreTheOnesTheDocumentSaysCannotBeSwitchedOff() {
        assertThat(Set.of(NotificationType.values()).stream()
                .filter(NotificationRules::isSecurity)
                .toList())
                .containsExactlyInAnyOrder(
                        NotificationType.ACCOUNT_VERIFICATION,
                        NotificationType.PASSWORD_RESET,
                        NotificationType.ACCOUNT_BLOCKED,
                        NotificationType.ACCOUNT_DELETION_SCHEDULED,
                        NotificationType.TRAINER_UNAVAILABLE);
    }

    @ParameterizedTest
    @EnumSource(NotificationType.class)
    void everyTypeIsEitherOptionalOrSecurityAndNeverBoth(NotificationType type) {
        assertThat(NotificationRules.isOptional(type)).isNotEqualTo(NotificationRules.isSecurity(type));
    }

    @Test
    void onlyTheOptionalTypesCanBeOfferedOnTheSettingsScreen() {
        assertThat(NotificationRules.optionalTypes())
                .doesNotContain(NotificationType.PASSWORD_RESET)
                .contains(NotificationType.MESSAGE_RECEIVED, NotificationType.VIDEO_EXPIRING);
    }

    /**
     * docs/12 §12.5 gives chat a window and nothing else one. A password reset that waited for
     * company would be a product that cannot let anybody back in.
     */
    @Test
    void onlyChatWaitsForCompany() {
        assertThat(NotificationRules.batchWindow(NotificationType.MESSAGE_RECEIVED))
                .isEqualTo(Duration.ofMinutes(15));
        for (NotificationType type : NotificationType.values()) {
            if (type != NotificationType.MESSAGE_RECEIVED) {
                assertThat(NotificationRules.batchWindow(type))
                        .as("%s leaves immediately", type)
                        .isZero();
            }
        }
    }

    /** A preference about volume must not become a preference about being locked out. */
    @ParameterizedTest
    @EnumSource(NotificationType.class)
    void aDigestNeverHoldsBackASecurityNotification(NotificationType type) {
        assertThat(NotificationRules.mayBeDigested(type)).isEqualTo(!NotificationRules.isSecurity(type));
    }
}

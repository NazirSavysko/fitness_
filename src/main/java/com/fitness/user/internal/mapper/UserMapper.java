package com.fitness.user.internal.mapper;

import com.fitness.user.api.TrainerLinkSummary;
import com.fitness.user.api.TrainerPublicProfile;
import com.fitness.user.api.TrainerSpecializationSummary;
import com.fitness.user.api.UserSummary;
import com.fitness.user.internal.domain.TrainerLink;
import com.fitness.user.internal.domain.TrainerProfile;
import com.fitness.user.internal.domain.TrainerSpecialization;
import com.fitness.user.internal.domain.UserProfile;
import com.fitness.user.internal.domain.UserSettings;
import com.fitness.user.internal.domain.WeightMeasurement;
import com.fitness.user.internal.service.ProfileView;
import com.fitness.user.internal.service.SettingsView;
import com.fitness.user.internal.service.SpecializationView;
import com.fitness.user.internal.service.TrainerDirectoryEntry;
import com.fitness.user.internal.service.TrainerLinkView;
import com.fitness.user.internal.service.TrainerProfileView;
import com.fitness.user.internal.service.WeightEntryView;
import java.util.Comparator;
import java.util.List;
import java.util.stream.Stream;
import org.jspecify.annotations.Nullable;

public final class UserMapper {

    private static final Comparator<TrainerSpecialization> SPECIALIZATION_ORDER = Comparator
            .comparingInt(TrainerSpecialization::sortOrder)
            .thenComparing(TrainerSpecialization::id);

    private static final Comparator<TrainerLink> LINK_ORDER = Comparator
            .comparingInt(TrainerLink::sortOrder)
            .thenComparing(TrainerLink::id);

    private UserMapper() {
    }

    public static ProfileView toProfileView(UserProfile profile) {
        return new ProfileView(
                profile.id(),
                profile.firstName(),
                profile.lastName(),
                profile.birthDate(),
                profile.gender(),
                profile.heightCm(),
                profile.experienceLevel(),
                profile.goal(),
                profile.activityLevel(),
                profile.photoMediaId(),
                profile.createdAt(),
                profile.updatedAt(),
                profile.version()
        );
    }

    public static SettingsView toSettingsView(UserSettings settings) {
        return new SettingsView(
                settings.userId(),
                settings.language(),
                settings.timezone(),
                settings.weightUnit(),
                settings.lengthUnit(),
                settings.restTimerSound(),
                settings.restTimerVibrate(),
                settings.updatedAt(),
                settings.version()
        );
    }

    public static WeightEntryView toWeightEntryView(WeightMeasurement measurement) {
        return new WeightEntryView(
                measurement.id(),
                measurement.weightKg(),
                measurement.measuredAt(),
                measurement.createdAt()
        );
    }

    public static SpecializationView toSpecializationView(TrainerSpecialization specialization) {
        return new SpecializationView(
                specialization.id(),
                specialization.code(),
                specialization.name(),
                specialization.sortOrder()
        );
    }

    public static TrainerProfileView toTrainerProfileView(TrainerProfile trainer) {
        return new TrainerProfileView(
                trainer.userId(),
                trainer.about(),
                trainer.experienceYears(),
                trainer.education(),
                trainer.acceptingClients(),
                trainer.specializations().stream()
                        .sorted(SPECIALIZATION_ORDER)
                        .map(UserMapper::toSpecializationView)
                        .toList(),
                trainer.links().stream()
                        .sorted(LINK_ORDER)
                        .map(link -> new TrainerLinkView(
                                link.id(), link.url(), link.title(), link.sortOrder()))
                        .toList(),
                trainer.createdAt(),
                trainer.updatedAt(),
                trainer.version()
        );
    }

    public static UserSummary toUserSummary(UserProfile profile) {
        return new UserSummary(profile.id(), displayName(profile), profile.photoMediaId());
    }

    public static TrainerPublicProfile toPublicTrainer(
            UserProfile profile,
            TrainerProfile trainer
    ) {
        List<TrainerSpecializationSummary> specializations = trainer.specializations().stream()
                .sorted(SPECIALIZATION_ORDER)
                .map(item -> new TrainerSpecializationSummary(item.id(), item.code(), item.name()))
                .toList();
        List<TrainerLinkSummary> links = trainer.links().stream()
                .sorted(LINK_ORDER)
                .map(link -> new TrainerLinkSummary(
                        link.id(), link.url(), link.title(), link.sortOrder()))
                .toList();
        return new TrainerPublicProfile(
                profile.id(),
                displayName(profile),
                profile.photoMediaId(),
                trainer.about(),
                trainer.experienceYears(),
                trainer.education(),
                trainer.acceptingClients(),
                specializations,
                links
        );
    }

    /** One directory row: enough to choose from, without the full card for every result. */
    public static TrainerDirectoryEntry toDirectoryEntry(UserProfile profile, TrainerProfile trainer) {
        return new TrainerDirectoryEntry(
                profile.id(),
                displayName(profile),
                profile.photoMediaId(),
                trainer.experienceYears(),
                trainer.acceptingClients(),
                trainer.specializations().stream()
                        .sorted(SPECIALIZATION_ORDER)
                        .map(item -> new TrainerSpecializationSummary(item.id(), item.code(), item.name()))
                        .toList()
        );
    }

    /** The name as every screen shows it. Public so the client card composes the same one. */
    public static @Nullable String displayNameOf(UserProfile profile) {
        return displayName(profile);
    }

    private static @Nullable String displayName(UserProfile profile) {
        String displayName = Stream.of(profile.firstName(), profile.lastName())
                .filter(value -> value != null && !value.isBlank())
                .map(String::strip)
                .reduce((left, right) -> left + " " + right)
                .orElse("");
        return displayName.isEmpty() ? null : displayName;
    }
}

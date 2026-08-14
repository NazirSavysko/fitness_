package com.fitness.user.web;

import com.fitness.shared.error.BadRequestException;
import com.fitness.shared.error.ErrorCode;
import com.fitness.user.internal.domain.ActivityLevel;
import com.fitness.user.internal.domain.ExperienceLevel;
import com.fitness.user.internal.domain.FitnessGoal;
import com.fitness.user.internal.domain.Gender;
import com.fitness.user.internal.domain.LengthUnit;
import com.fitness.user.internal.domain.WeightUnit;
import com.fitness.user.internal.service.PatchValue;
import com.fitness.user.internal.service.ProfilePatch;
import com.fitness.user.internal.service.SettingsPatch;
import com.fitness.user.internal.service.TrainerLinkCommand;
import com.fitness.user.internal.service.TrainerProfilePatch;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.format.DateTimeParseException;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.node.ObjectNode;

final class MergePatchMapper {

    private static final Set<String> PROFILE_FIELDS = Set.of(
            "firstName", "lastName", "birthDate", "gender", "heightCm",
            "experienceLevel", "goal", "activityLevel"
    );
    private static final Set<String> SETTINGS_FIELDS = Set.of(
            "language", "timezone", "weightUnit", "lengthUnit",
            "restTimerSound", "restTimerVibrate"
    );
    private static final Set<String> TRAINER_FIELDS = Set.of(
            "about", "experienceYears", "education", "acceptingClients",
            "specializationIds", "links"
    );

    private MergePatchMapper() {
    }

    static ProfilePatch profile(ObjectNode document) {
        rejectUnknown(document, PROFILE_FIELDS);
        PatchValue<Gender> gender = document.get("gender") != null && document.get("gender").isNull()
                ? PatchValue.of(Gender.UNSPECIFIED)
                : enumValue(document, "gender", Gender.class, true);
        return new ProfilePatch(
                string(document, "firstName", true),
                string(document, "lastName", true),
                localDate(document, "birthDate"),
                gender,
                decimal(document, "heightCm"),
                enumValue(document, "experienceLevel", ExperienceLevel.class, true),
                enumValue(document, "goal", FitnessGoal.class, true),
                enumValue(document, "activityLevel", ActivityLevel.class, true)
        );
    }

    static SettingsPatch settings(ObjectNode document) {
        rejectUnknown(document, SETTINGS_FIELDS);
        return new SettingsPatch(
                string(document, "language", false),
                string(document, "timezone", false),
                enumValue(document, "weightUnit", WeightUnit.class, false),
                enumValue(document, "lengthUnit", LengthUnit.class, false),
                bool(document, "restTimerSound", false),
                bool(document, "restTimerVibrate", false)
        );
    }

    static TrainerProfilePatch trainer(ObjectNode document) {
        rejectUnknown(document, TRAINER_FIELDS);
        return new TrainerProfilePatch(
                string(document, "about", true),
                integer(document, "experienceYears", true),
                string(document, "education", true),
                bool(document, "acceptingClients", false),
                uuidList(document, "specializationIds"),
                linkList(document, "links")
        );
    }

    private static PatchValue<String> string(ObjectNode document, String field, boolean nullable) {
        JsonNode node = document.get(field);
        if (node == null) {
            return PatchValue.absent();
        }
        if (node.isNull()) {
            return nullable ? PatchValue.clear() : throwNullNotAllowed(field);
        }
        if (!node.isString()) {
            throw invalidField(field, "must be a string");
        }
        return PatchValue.of(node.asString());
    }

    private static PatchValue<LocalDate> localDate(ObjectNode document, String field) {
        JsonNode node = document.get(field);
        if (node == null) {
            return PatchValue.absent();
        }
        if (node.isNull()) {
            return PatchValue.clear();
        }
        if (!node.isString()) {
            throw invalidField(field, "must be an ISO-8601 date");
        }
        try {
            return PatchValue.of(LocalDate.parse(node.asString()));
        } catch (DateTimeParseException exception) {
            throw invalidField(field, "must be an ISO-8601 date");
        }
    }

    private static PatchValue<BigDecimal> decimal(ObjectNode document, String field) {
        JsonNode node = document.get(field);
        if (node == null) {
            return PatchValue.absent();
        }
        if (node.isNull()) {
            return PatchValue.clear();
        }
        if (!node.isNumber()) {
            throw invalidField(field, "must be a number");
        }
        return PatchValue.of(node.decimalValue());
    }

    private static PatchValue<Integer> integer(ObjectNode document, String field, boolean nullable) {
        JsonNode node = document.get(field);
        if (node == null) {
            return PatchValue.absent();
        }
        if (node.isNull()) {
            return nullable ? PatchValue.clear() : throwNullNotAllowed(field);
        }
        if (!node.isIntegralNumber() || !node.canConvertToInt()) {
            throw invalidField(field, "must be an integer");
        }
        return PatchValue.of(node.intValue());
    }

    private static PatchValue<Boolean> bool(ObjectNode document, String field, boolean nullable) {
        JsonNode node = document.get(field);
        if (node == null) {
            return PatchValue.absent();
        }
        if (node.isNull()) {
            return nullable ? PatchValue.clear() : throwNullNotAllowed(field);
        }
        if (!node.isBoolean()) {
            throw invalidField(field, "must be a boolean");
        }
        return PatchValue.of(node.booleanValue());
    }

    private static <E extends Enum<E>> PatchValue<E> enumValue(
            ObjectNode document,
            String field,
            Class<E> enumType,
            boolean nullable) {
        JsonNode node = document.get(field);
        if (node == null) {
            return PatchValue.absent();
        }
        if (node.isNull()) {
            return nullable ? PatchValue.clear() : throwNullNotAllowed(field);
        }
        if (!node.isString()) {
            throw invalidField(field, "must be a string enum value");
        }
        try {
            return PatchValue.of(Enum.valueOf(enumType, node.asString()));
        } catch (IllegalArgumentException exception) {
            throw invalidField(field, "contains an unsupported value");
        }
    }

    private static PatchValue<List<UUID>> uuidList(ObjectNode document, String field) {
        JsonNode node = document.get(field);
        if (node == null) {
            return PatchValue.absent();
        }
        if (node.isNull()) {
            return PatchValue.clear();
        }
        if (!node.isArray()) {
            throw invalidField(field, "must be an array");
        }
        List<UUID> values = new ArrayList<>(node.size());
        for (JsonNode item : node.values()) {
            if (!item.isString()) {
                throw invalidField(field, "must contain UUID strings");
            }
            try {
                values.add(UUID.fromString(item.asString()));
            } catch (IllegalArgumentException exception) {
                throw invalidField(field, "must contain UUID strings");
            }
        }
        return values.isEmpty() ? PatchValue.clear() : PatchValue.of(List.copyOf(values));
    }

    private static PatchValue<List<TrainerLinkCommand>> linkList(ObjectNode document, String field) {
        JsonNode node = document.get(field);
        if (node == null) {
            return PatchValue.absent();
        }
        if (node.isNull()) {
            return PatchValue.clear();
        }
        if (!node.isArray()) {
            throw invalidField(field, "must be an array");
        }
        List<TrainerLinkCommand> links = new ArrayList<>(node.size());
        for (JsonNode item : node.values()) {
            if (!(item instanceof ObjectNode link)) {
                throw invalidField(field, "must contain objects");
            }
            rejectUnknown(link, Set.of("url", "title"));
            JsonNode url = link.get("url");
            if (url == null || !url.isString()) {
                throw invalidField("links.url", "is required and must be a string");
            }
            JsonNode title = link.get("title");
            if (title != null && !title.isNull() && !title.isString()) {
                throw invalidField("links.title", "must be a string or null");
            }
            links.add(new TrainerLinkCommand(
                    url.asString(),
                    title == null || title.isNull() ? null : title.asString()
            ));
        }
        return links.isEmpty() ? PatchValue.clear() : PatchValue.of(List.copyOf(links));
    }

    private static void rejectUnknown(ObjectNode document, Set<String> allowed) {
        for (String field : document.propertyNames()) {
            if (!allowed.contains(field)) {
                throw new BadRequestException(ErrorCode.UNKNOWN_FIELD, "Unknown or immutable field: " + field);
            }
        }
    }

    private static <T> PatchValue<T> throwNullNotAllowed(String field) {
        throw invalidField(field, "cannot be null");
    }

    private static BadRequestException invalidField(String field, String rule) {
        return new BadRequestException(ErrorCode.VALIDATION_FAILED, field + " " + rule + ".");
    }
}

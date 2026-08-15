package com.fitness.exercise.internal.seed;

import com.fitness.exercise.api.MeasurementType;
import com.fitness.exercise.internal.domain.Difficulty;
import com.fitness.exercise.internal.domain.ExerciseCharacter;
import com.fitness.exercise.internal.domain.MovementType;
import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.regex.Pattern;
import lombok.RequiredArgsConstructor;
import org.jspecify.annotations.Nullable;
import org.springframework.stereotype.Component;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;

@Component
@RequiredArgsConstructor
final class SeedDatasetParser {

    private static final Pattern REPEATED_WHITESPACE = Pattern.compile("\\s+");
    private static final Pattern HTML_TAG = Pattern.compile("(?s).*<[^>]+>.*");
    private static final Pattern TIME_NAME = Pattern.compile("(?i).*(?:^|[^a-z])(plank|hang)(?:$|[^a-z]).*");

    private final ObjectMapper objectMapper;

    List<SeedExerciseDefinition> parse(byte[] json, SeedMapping mapping) {
        JsonNode root;
        try {
            root = objectMapper.readTree(json);
        } catch (RuntimeException exception) {
            throw new ExerciseSeedImportException(
                    new SeedImportProblem(0, null, "source", null, "invalid JSON"), exception);
        }
        if (root == null || !root.isArray()) {
            throw new ExerciseSeedImportException(List.of(
                    new SeedImportProblem(0, null, "source", null, "root must be a JSON array")));
        }

        List<SeedExerciseDefinition> definitions = new ArrayList<>();
        List<SeedImportProblem> problems = new ArrayList<>();
        int rowNumber = 0;
        for (JsonNode row : root.values()) {
            rowNumber++;
            SeedExerciseDefinition definition = parseRow(row, rowNumber, mapping, problems);
            if (definition != null) {
                definitions.add(definition);
            }
        }
        if (rowNumber == 0) {
            problems.add(new SeedImportProblem(0, null, "source", null,
                    "dataset must contain at least one exercise"));
        }
        if (!problems.isEmpty()) {
            throw new ExerciseSeedImportException(problems);
        }
        return List.copyOf(definitions);
    }

    private static @Nullable SeedExerciseDefinition parseRow(
            JsonNode row,
            int rowNumber,
            SeedMapping mapping,
            List<SeedImportProblem> problems
    ) {
        if (!row.isObject()) {
            problems.add(new SeedImportProblem(rowNumber, null, "row", row.toString(), "must be an object"));
            return null;
        }

        String externalId = requiredText(row, "id", rowNumber, null, problems);
        String rawName = requiredText(row, "name", rowNumber, externalId, problems);
        String name = normalizeName(rawName, rowNumber, externalId, problems);

        List<String> sourcePrimary = textList(row.get("primaryMuscles"), "primaryMuscles", rowNumber,
                externalId, problems, false);
        List<String> sourceSecondary = textList(row.get("secondaryMuscles"), "secondaryMuscles", rowNumber,
                externalId, problems, true);
        List<String> sourceEquipment = textList(row.get("equipment"), "equipment", rowNumber,
                externalId, problems, true);
        if (sourceEquipment.isEmpty()) {
            sourceEquipment = List.of("none");
        }

        List<String> primaryCodes = mapAll("muscle", sourcePrimary, "primaryMuscles", rowNumber,
                externalId, mapping, problems);
        if (sourcePrimary.isEmpty()) {
            problems.add(new SeedImportProblem(rowNumber, externalId, "primaryMuscles", null,
                    "at least one value is required"));
        }
        List<String> secondaryCodes = new ArrayList<>(mapAll("muscle", sourceSecondary, "secondaryMuscles",
                rowNumber, externalId, mapping, problems));
        if (primaryCodes.size() > 1) {
            secondaryCodes.addAll(primaryCodes.subList(1, primaryCodes.size()));
        }
        String primaryCode = primaryCodes.isEmpty() ? "" : primaryCodes.getFirst();
        secondaryCodes = distinctExcluding(secondaryCodes, primaryCode);

        List<String> equipmentCodes = distinctExcluding(mapAll("equipment", sourceEquipment, "equipment",
                rowNumber, externalId, mapping, problems), "");

        String description = description(row.get("instructions"), rowNumber, externalId, problems);
        Difficulty difficulty = mappedEnum(row, "level", "level", Difficulty.class, rowNumber,
                externalId, mapping, problems, false);
        ExerciseCharacter character = mappedEnum(row, "mechanic", "mechanic", ExerciseCharacter.class,
                rowNumber, externalId, mapping, problems, true);
        MovementType movementType = movementType(row.get("category"));
        String imageReference = firstText(row.get("images"), "images", rowNumber, externalId, problems);

        if (externalId.isBlank() || name.isBlank() || primaryCode.isBlank() || equipmentCodes.isEmpty()) {
            return null;
        }
        MeasurementType measurementType = deriveMeasurement(name, equipmentCodes);
        return SeedExerciseDefinition.builder()
                .rowNumber(rowNumber)
                .externalId(externalId)
                .name(name)
                .description(description)
                .primaryMuscleCode(primaryCode)
                .secondaryMuscleCodes(secondaryCodes)
                .equipmentCodes(equipmentCodes)
                .measurementType(measurementType)
                .character(character)
                .movementType(movementType)
                .difficulty(difficulty)
                .laterality(null)
                .imageReference(imageReference)
                .build();
    }

    private static String requiredText(
            JsonNode row,
            String field,
            int rowNumber,
            @Nullable String externalId,
            List<SeedImportProblem> problems
    ) {
        JsonNode value = row.get(field);
        if (value == null || !value.isString() || value.asString().isBlank()) {
            problems.add(new SeedImportProblem(rowNumber, externalId, field,
                    value == null ? null : value.toString(), "non-blank string is required"));
            return "";
        }
        return value.asString().trim();
    }

    private static String normalizeName(
            String value,
            int rowNumber,
            @Nullable String externalId,
            List<SeedImportProblem> problems
    ) {
        if (value.codePoints().anyMatch(Character::isISOControl)) {
            problems.add(new SeedImportProblem(rowNumber, externalId, "name", value,
                    "control characters are not allowed"));
        }
        String normalized = REPEATED_WHITESPACE.matcher(value.trim()).replaceAll(" ");
        if (normalized.length() < 2 || normalized.length() > 120) {
            problems.add(new SeedImportProblem(rowNumber, externalId, "name", value,
                    "trimmed length must be between 2 and 120"));
        }
        return normalized;
    }

    private static List<String> textList(
            @Nullable JsonNode node,
            String field,
            int rowNumber,
            @Nullable String externalId,
            List<SeedImportProblem> problems,
            boolean nullable
    ) {
        if (node == null || node.isNull()) {
            if (!nullable) {
                problems.add(new SeedImportProblem(rowNumber, externalId, field, null, "array is required"));
            }
            return List.of();
        }
        if (node.isString()) {
            return node.asString().isBlank() ? List.of() : List.of(node.asString().trim());
        }
        if (!node.isArray()) {
            problems.add(new SeedImportProblem(rowNumber, externalId, field, node.toString(),
                    "must be a string or an array of strings"));
            return List.of();
        }
        List<String> values = new ArrayList<>();
        for (JsonNode item : node.values()) {
            if (!item.isString() || item.asString().isBlank()) {
                problems.add(new SeedImportProblem(rowNumber, externalId, field, item.toString(),
                        "every value must be a non-blank string"));
            } else {
                values.add(item.asString().trim());
            }
        }
        return List.copyOf(values);
    }

    private static List<String> mapAll(
            String namespace,
            List<String> sourceValues,
            String field,
            int rowNumber,
            @Nullable String externalId,
            SeedMapping mapping,
            List<SeedImportProblem> problems
    ) {
        List<String> mapped = new ArrayList<>();
        for (String sourceValue : sourceValues) {
            mapping.find(namespace, sourceValue).ifPresentOrElse(
                    mapped::add,
                    () -> problems.add(new SeedImportProblem(rowNumber, externalId, field, sourceValue,
                            "no mapping exists")));
        }
        return List.copyOf(mapped);
    }

    private static <E extends Enum<E>> @Nullable E mappedEnum(
            JsonNode row,
            String jsonField,
            String namespace,
            Class<E> type,
            int rowNumber,
            @Nullable String externalId,
            SeedMapping mapping,
            List<SeedImportProblem> problems,
            boolean nullable
    ) {
        JsonNode node = row.get(jsonField);
        if (node == null || node.isNull() || (node.isString() && node.asString().isBlank())) {
            if (!nullable) {
                problems.add(new SeedImportProblem(rowNumber, externalId, jsonField, null, "value is required"));
            }
            return null;
        }
        if (!node.isString()) {
            problems.add(new SeedImportProblem(rowNumber, externalId, jsonField, node.toString(),
                    "must be a string"));
            return null;
        }
        String sourceValue = node.asString();
        String mapped = mapping.find(namespace, sourceValue).orElse(null);
        if (mapped == null) {
            problems.add(new SeedImportProblem(rowNumber, externalId, jsonField, sourceValue,
                    "no mapping exists"));
            return null;
        }
        try {
            return Enum.valueOf(type, mapped);
        } catch (IllegalArgumentException exception) {
            problems.add(new SeedImportProblem(rowNumber, externalId, jsonField, mapped,
                    "mapping targets an unknown " + type.getSimpleName()));
            return null;
        }
    }

    private static @Nullable String description(
            @Nullable JsonNode node,
            int rowNumber,
            @Nullable String externalId,
            List<SeedImportProblem> problems
    ) {
        List<String> instructions = textList(node, "instructions", rowNumber, externalId, problems, true);
        if (instructions.isEmpty()) {
            return null;
        }
        String result = String.join(System.lineSeparator(), instructions).trim();
        if (result.length() > 4000) {
            problems.add(new SeedImportProblem(rowNumber, externalId, "instructions", null,
                    "combined description exceeds 4000 characters"));
        }
        if (HTML_TAG.matcher(result).matches()) {
            problems.add(new SeedImportProblem(rowNumber, externalId, "instructions", null,
                    "HTML tags are not allowed"));
        }
        return result;
    }

    private static @Nullable String firstText(
            @Nullable JsonNode node,
            String field,
            int rowNumber,
            @Nullable String externalId,
            List<SeedImportProblem> problems
    ) {
        List<String> values = textList(node, field, rowNumber, externalId, problems, true);
        return values.isEmpty() ? null : values.getFirst();
    }

    private static @Nullable MovementType movementType(@Nullable JsonNode category) {
        if (category != null && category.isString()
                && "cardio".equals(category.asString().trim().toLowerCase(Locale.ROOT))) {
            return MovementType.CARDIO;
        }
        return null;
    }

    private static MeasurementType deriveMeasurement(String name, List<String> equipmentCodes) {
        if (TIME_NAME.matcher(name).matches()) {
            return MeasurementType.TIME;
        }
        if (equipmentCodes.contains("BODYWEIGHT") || equipmentCodes.contains("NONE")) {
            return MeasurementType.REPS_ONLY;
        }
        return MeasurementType.WEIGHT_REPS;
    }

    private static List<String> distinctExcluding(List<String> values, String excluded) {
        LinkedHashSet<String> distinct = new LinkedHashSet<>(values);
        distinct.remove(excluded);
        return List.copyOf(distinct);
    }
}

package com.fitness.exercise.web;

import com.fitness.shared.web.PageResponse;
import com.fitness.exercise.internal.service.ExerciseReferenceService;
import com.fitness.exercise.web.dto.EquipmentResponse;
import com.fitness.exercise.web.dto.MuscleGroupResponse;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.PageRequest;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/{version}")
@RequiredArgsConstructor
public class ExerciseReferenceController {

    private final ExerciseReferenceService references;

    @GetMapping(path = "/exercise-muscle-groups", version = "1")
    public PageResponse<MuscleGroupResponse> muscleGroups(
            @RequestParam(defaultValue = "0") @Min(0) int page,
            @RequestParam(defaultValue = "20") @Min(1) @Max(100) int size) {
        return PageResponse.from(references.listActiveMuscleGroups(PageRequest.of(page, size))
                .map(ExerciseWebMapper::toMuscleGroup));
    }

    @GetMapping(path = "/exercise-equipment", version = "1")
    public PageResponse<EquipmentResponse> equipment(
            @RequestParam(defaultValue = "0") @Min(0) int page,
            @RequestParam(defaultValue = "20") @Min(1) @Max(100) int size) {
        return PageResponse.from(references.listActiveEquipment(PageRequest.of(page, size))
                .map(ExerciseWebMapper::toEquipment));
    }
}

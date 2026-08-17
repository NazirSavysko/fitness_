package com.fitness.exercise.web;

import com.fitness.shared.web.PageResponse;
import com.fitness.exercise.internal.service.ExerciseReferenceService;
import com.fitness.exercise.internal.service.ReferenceCommand;
import com.fitness.exercise.web.dto.EquipmentResponse;
import com.fitness.exercise.web.dto.MuscleGroupResponse;
import com.fitness.exercise.web.dto.ReferenceEntryRequest;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import java.net.URI;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.PageRequest;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/{version}/admin")
@PreAuthorize("hasRole('ADMIN') and @exerciseWebAccess.emailVerified()")
@RequiredArgsConstructor
public class AdminExerciseReferenceController {

    private final ExerciseReferenceService references;

    @GetMapping(path = "/exercise-muscle-groups", version = "1")
    public PageResponse<MuscleGroupResponse> muscleGroups(
            @RequestParam(defaultValue = "0") @Min(0) int page,
            @RequestParam(defaultValue = "20") @Min(1) @Max(100) int size) {
        return PageResponse.from(references.listAllMuscleGroups(PageRequest.of(page, size))
                .map(ExerciseWebMapper::toMuscleGroup));
    }

    @PostMapping(path = "/exercise-muscle-groups", version = "1")
    public ResponseEntity<MuscleGroupResponse> createMuscleGroup(
            @Valid @RequestBody ReferenceEntryRequest request) {
        MuscleGroupResponse created = ExerciseWebMapper.toMuscleGroup(
                references.createMuscleGroup(toCommand(request))
        );
        return ResponseEntity.created(
                URI.create("/api/v1/admin/exercise-muscle-groups/" + created.id())
        ).body(created);
    }

    @GetMapping(path = "/exercise-muscle-groups/{id}", version = "1")
    public MuscleGroupResponse muscleGroup(@PathVariable UUID id) {
        return ExerciseWebMapper.toMuscleGroup(references.getMuscleGroup(id));
    }

    @PutMapping(path = "/exercise-muscle-groups/{id}", version = "1")
    public MuscleGroupResponse updateMuscleGroup(
            @PathVariable UUID id,
            @Valid @RequestBody ReferenceEntryRequest request) {
        return ExerciseWebMapper.toMuscleGroup(references.updateMuscleGroup(id, toCommand(request)));
    }

    @PostMapping(path = "/exercise-muscle-groups/{id}/deactivate", version = "1")
    public MuscleGroupResponse deactivateMuscleGroup(@PathVariable UUID id) {
        return ExerciseWebMapper.toMuscleGroup(references.deactivateMuscleGroup(id));
    }

    @GetMapping(path = "/exercise-equipment", version = "1")
    public PageResponse<EquipmentResponse> equipment(
            @RequestParam(defaultValue = "0") @Min(0) int page,
            @RequestParam(defaultValue = "20") @Min(1) @Max(100) int size) {
        return PageResponse.from(references.listAllEquipment(PageRequest.of(page, size))
                .map(ExerciseWebMapper::toEquipment));
    }

    @PostMapping(path = "/exercise-equipment", version = "1")
    public ResponseEntity<EquipmentResponse> createEquipment(
            @Valid @RequestBody ReferenceEntryRequest request) {
        EquipmentResponse created = ExerciseWebMapper.toEquipment(
                references.createEquipment(toCommand(request))
        );
        return ResponseEntity.created(
                URI.create("/api/v1/admin/exercise-equipment/" + created.id())
        ).body(created);
    }

    @GetMapping(path = "/exercise-equipment/{id}", version = "1")
    public EquipmentResponse equipment(@PathVariable UUID id) {
        return ExerciseWebMapper.toEquipment(references.getEquipment(id));
    }

    @PutMapping(path = "/exercise-equipment/{id}", version = "1")
    public EquipmentResponse updateEquipment(
            @PathVariable UUID id,
            @Valid @RequestBody ReferenceEntryRequest request) {
        return ExerciseWebMapper.toEquipment(references.updateEquipment(id, toCommand(request)));
    }

    @PostMapping(path = "/exercise-equipment/{id}/deactivate", version = "1")
    public EquipmentResponse deactivateEquipment(@PathVariable UUID id) {
        return ExerciseWebMapper.toEquipment(references.deactivateEquipment(id));
    }

    private static ReferenceCommand toCommand(ReferenceEntryRequest request) {
        return new ReferenceCommand(
                request.code(),
                request.name(),
                request.bodyPart(),
                request.orderIndex(),
                request.active().booleanValue()
        );
    }
}

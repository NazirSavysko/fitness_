package com.fitness.user.web;

import com.fitness.user.api.TrainerPublicProfile;
import com.fitness.user.internal.service.SpecializationView;
import com.fitness.user.internal.service.TrainerService;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import java.util.UUID;
import org.jspecify.annotations.Nullable;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/{version}")
public final class TrainerDirectoryController {

    private final TrainerService trainerService;

    public TrainerDirectoryController(TrainerService trainerService) {
        this.trainerService = trainerService;
    }

    @GetMapping(path = "/trainers/{trainerId}", version = "1")
    public TrainerPublicProfile getTrainer(@PathVariable UUID trainerId) {
        return trainerService.getPublicTrainerProfile(trainerId);
    }

    @GetMapping(path = "/trainer-specializations", version = "1")
    public CursorPageResponse<SpecializationView> listSpecializations(
            @RequestParam(required = false) @Nullable String cursor,
            @RequestParam(defaultValue = "20") @Min(1) @Max(100) int limit) {
        return SpecializationCursor.page(trainerService.listSpecializations(), cursor, limit);
    }
}

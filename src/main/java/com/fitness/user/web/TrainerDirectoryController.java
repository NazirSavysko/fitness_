package com.fitness.user.web;

import com.fitness.shared.web.PageResponse;
import com.fitness.user.api.TrainerPublicProfile;
import com.fitness.user.internal.service.SpecializationView;
import com.fitness.user.internal.service.TrainerDirectoryEntry;
import com.fitness.user.internal.service.TrainerSearchQuery;
import com.fitness.user.internal.service.TrainerService;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.Size;
import java.util.List;
import java.util.UUID;
import org.springframework.data.domain.PageRequest;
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

    /**
     * The trainer directory (docs/09 §9.1): search by name and specialisation, showing only trainers
     * who are open to requests unless asked otherwise.
     *
     * <p>Paginated, like every list (docs/31 item 46). {@code acceptingClients} defaults to true
     * because docs/03 §3.4 keeps a trainer with the switch off out of search, and sending a request to
     * one is refused anyway (docs/09 §9.3).
     */
    @GetMapping(path = "/trainers", version = "1")
    public PageResponse<TrainerDirectoryEntry> searchTrainers(
            @RequestParam(required = false) @Nullable @Size(max = 100) String name,
            @RequestParam(required = false) @Nullable List<UUID> specializationId,
            @RequestParam(defaultValue = "true") boolean acceptingClients,
            @RequestParam(defaultValue = "0") @Min(0) int page,
            @RequestParam(defaultValue = "20") @Min(1) @Max(100) int size) {
        return PageResponse.from(trainerService.searchTrainers(
                TrainerSearchQuery.of(name, specializationId, acceptingClients),
                PageRequest.of(page, size)));
    }

    @GetMapping(path = "/trainers/{trainerId}", version = "1")
    public TrainerPublicProfile getTrainer(@PathVariable UUID trainerId) {
        return trainerService.getPublicTrainerProfile(trainerId);
    }

    /**
     * A reference list of a handful of rows, served in the same envelope as every other list
     * (docs/24 §24.4 item 12). It is short enough to page in memory, but a client should not need a
     * second pagination code path to read it.
     */
    @GetMapping(path = "/trainer-specializations", version = "1")
    public PageResponse<SpecializationView> listSpecializations(
            @RequestParam(defaultValue = "0") @Min(0) int page,
            @RequestParam(defaultValue = "20") @Min(1) @Max(100) int size) {
        return PageResponse.of(trainerService.listSpecializations(), page, size);
    }
}

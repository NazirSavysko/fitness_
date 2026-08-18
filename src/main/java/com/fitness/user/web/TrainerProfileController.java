package com.fitness.user.web;

import com.fitness.shared.web.ETags;
import com.fitness.user.internal.service.CreateTrainerProfileCommand;
import com.fitness.user.internal.service.TrainerLinkCommand;
import com.fitness.user.internal.service.TrainerProfileView;
import com.fitness.user.internal.service.TrainerService;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import java.net.URI;
import java.util.List;
import java.util.UUID;
import org.jspecify.annotations.Nullable;
import org.springframework.http.HttpHeaders;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import tools.jackson.databind.node.ObjectNode;

@RestController
@RequestMapping("/api/{version}/me/trainer-profile")
public final class TrainerProfileController {

    private static final String MERGE_PATCH = "application/merge-patch+json";
    private final TrainerService trainerService;

    public TrainerProfileController(TrainerService trainerService) {
        this.trainerService = trainerService;
    }

    @GetMapping(version = "1")
    public ResponseEntity<TrainerProfileView> getTrainerProfile() {
        return response(trainerService.getCurrentTrainerProfile());
    }

    @PostMapping(version = "1")
    public ResponseEntity<TrainerProfileView> createTrainerProfile(
            @Valid @RequestBody CreateTrainerProfileRequest request) {
        TrainerProfileView created = trainerService.createCurrentTrainerProfile(request.toCommand());
        return ResponseEntity.created(URI.create("/api/v1/me/trainer-profile"))
                .eTag(ETags.fromVersion(created.version()))
                .body(created);
    }

    @PatchMapping(version = "1", consumes = MERGE_PATCH)
    public ResponseEntity<TrainerProfileView> patchTrainerProfile(
            @RequestHeader(value = HttpHeaders.IF_MATCH, required = false) @Nullable String ifMatch,
            @RequestBody ObjectNode document) {
        return response(trainerService.patchCurrentTrainerProfile(
                MergePatchMapper.trainer(document),
                ETags.requireVersion(ifMatch)
        ));
    }

    private static ResponseEntity<TrainerProfileView> response(TrainerProfileView view) {
        return ResponseEntity.ok()
                .eTag(ETags.fromVersion(view.version()))
                .body(view);
    }

    public record CreateTrainerProfileRequest(
            @Nullable @Size(max = 2000) String about,
            @Nullable @Min(0) @Max(80) Integer experienceYears,
            @Nullable @Size(max = 2000) String education,
            @NotNull Boolean acceptingClients,
            @Nullable @Size(max = 10) List<@NotNull UUID> specializationIds,
            @Nullable @Size(max = 5) List<@NotNull @Valid TrainerLinkRequest> links
    ) {

        CreateTrainerProfileCommand toCommand() {
            List<UUID> safeSpecializations = specializationIds == null ? List.of() : List.copyOf(specializationIds);
            List<TrainerLinkCommand> safeLinks = links == null
                    ? List.of()
                    : links.stream().map(TrainerLinkRequest::toCommand).toList();
            return new CreateTrainerProfileCommand(
                    about,
                    experienceYears,
                    education,
                    acceptingClients.booleanValue(),
                    safeSpecializations,
                    safeLinks
            );
        }
    }

    public record TrainerLinkRequest(
            @NotBlank @Size(max = 2048)
            @Pattern(regexp = "(?i)^https?://\\S+$") String url,
            @Nullable @Size(max = 120) String title
    ) {

        TrainerLinkCommand toCommand() {
            return new TrainerLinkCommand(url, title);
        }
    }
}

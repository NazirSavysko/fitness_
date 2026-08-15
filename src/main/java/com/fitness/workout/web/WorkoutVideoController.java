package com.fitness.workout.web;

import com.fitness.workout.internal.service.WorkoutVideoService;
import com.fitness.workout.web.dto.WorkoutRequests;
import com.fitness.workout.web.dto.WorkoutResponses;
import jakarta.validation.Valid;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * docs/11 §11.4. The client asks here rather than asking storage directly, because the right to
 * upload depends on having an active trainer and storage knows nothing about trainers.
 *
 * <p>The file itself goes straight from the phone to storage over the returned link; the
 * application server never carries the bytes.
 */
@RestController
@RequestMapping("/api/{version}/workouts/{workoutId}/sets/{setId}/video")
@PreAuthorize("@workoutWebAccess.emailVerified()")
@RequiredArgsConstructor
public class WorkoutVideoController {

    private final WorkoutVideoService videos;

    @PostMapping(version = "1")
    public WorkoutResponses.VideoTicketResponse requestUpload(
            @PathVariable UUID workoutId,
            @PathVariable UUID setId,
            @Valid @RequestBody WorkoutRequests.VideoUploadRequest request) {
        return WorkoutWebMapper.toTicket(
                videos.requestUpload(workoutId, setId, WorkoutWebMapper.toVideoRequest(request)));
    }

    @PostMapping(path = "/confirm", version = "1")
    public ResponseEntity<Void> confirmUpload(
            @PathVariable UUID workoutId,
            @PathVariable UUID setId,
            @Valid @RequestBody WorkoutRequests.ConfirmVideoRequest request) {
        videos.confirmUpload(workoutId, setId, request.mediaFileId());
        return ResponseEntity.noContent().build();
    }
}

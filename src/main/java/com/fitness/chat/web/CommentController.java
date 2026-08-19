package com.fitness.chat.web;

import com.fitness.chat.internal.service.ChatViews;
import com.fitness.chat.internal.service.CommentService;
import jakarta.validation.Valid;
import java.util.List;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

/**
 * <pre>
 * POST   /api/v1/workouts/{workoutId}/comments
 * GET    /api/v1/workouts/{workoutId}/comments
 * DELETE /api/v1/workout-comments/{commentId}
 * POST   /api/v1/videos/{videoId}/comments
 * GET    /api/v1/videos/{videoId}/comments
 * POST   /api/v1/workouts/comments/counts
 * </pre>
 *
 * <p>The paths sit under {@code /workouts} and {@code /videos} because that is where a reader thinks
 * a comment lives, but the module behind them is this one. {@code workout} owns what happened;
 * {@code chat} owns what was said about it, and neither knows the other exists.
 *
 * <p>{@code /workouts/comments/counts} is a POST carrying a list of identifiers rather than a GET
 * with a query string, for the same reason as the activity endpoint: a page of sessions is longer
 * than a URL should be, and a URL limit is a bad reason to break a screen.
 */
@RestController
@RequestMapping("/api/{version}")
@PreAuthorize("@chatWebAccess.emailVerified()")
@RequiredArgsConstructor
public class CommentController {

    private final CommentService comments;

    @PostMapping(path = "/workouts/comments/counts", version = "1")
    public List<ChatViews.CommentCount> counts(
            @Valid @RequestBody ChatDtos.CommentCountsRequest request) {
        return comments.commentCounts(request.workoutIds());
    }

    @PostMapping(path = "/workouts/{workoutId}/comments", version = "1")
    @ResponseStatus(HttpStatus.CREATED)
    public ChatViews.Comment commentOnWorkout(
            @PathVariable UUID workoutId, @Valid @RequestBody ChatDtos.CommentRequest request) {
        return comments.commentOnWorkout(workoutId, request.body());
    }

    @GetMapping(path = "/workouts/{workoutId}/comments", version = "1")
    public List<ChatViews.Comment> commentsOnWorkout(@PathVariable UUID workoutId) {
        return comments.commentsOnWorkout(workoutId);
    }

    @DeleteMapping(path = "/workout-comments/{commentId}", version = "1")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void deleteWorkoutComment(@PathVariable UUID commentId) {
        comments.deleteWorkoutComment(commentId);
    }

    @PostMapping(path = "/videos/{videoId}/comments", version = "1")
    @ResponseStatus(HttpStatus.CREATED)
    public ChatViews.Comment commentOnVideo(
            @PathVariable UUID videoId, @Valid @RequestBody ChatDtos.CommentRequest request) {
        return comments.commentOnVideo(videoId, request.body());
    }

    @GetMapping(path = "/videos/{videoId}/comments", version = "1")
    public List<ChatViews.Comment> commentsOnVideo(@PathVariable UUID videoId) {
        return comments.commentsOnVideo(videoId);
    }
}

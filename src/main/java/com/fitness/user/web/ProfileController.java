package com.fitness.user.web;

import com.fitness.shared.web.ETags;
import com.fitness.user.internal.service.ProfilePhotoService;
import com.fitness.user.internal.service.ProfileService;
import com.fitness.user.internal.service.ProfileView;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotNull;
import java.util.UUID;
import org.jspecify.annotations.Nullable;
import org.springframework.http.HttpHeaders;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import tools.jackson.databind.node.ObjectNode;

@RestController
@RequestMapping("/api/{version}/me/profile")
public final class ProfileController {

    private static final String MERGE_PATCH = "application/merge-patch+json";

    private final ProfileService profileService;
    private final ProfilePhotoService photoService;

    public ProfileController(ProfileService profileService, ProfilePhotoService photoService) {
        this.profileService = profileService;
        this.photoService = photoService;
    }

    @GetMapping(version = "1")
    public ResponseEntity<ProfileView> getProfile() {
        return response(profileService.getCurrentProfile());
    }

    @PatchMapping(version = "1", consumes = MERGE_PATCH)
    public ResponseEntity<ProfileView> patchProfile(
            @RequestHeader(value = HttpHeaders.IF_MATCH, required = false) @Nullable String ifMatch,
            @RequestBody ObjectNode document) {
        ProfileView view = profileService.patchCurrentProfile(
                MergePatchMapper.profile(document),
                ETags.requireVersion(ifMatch)
        );
        return response(view);
    }

    @PutMapping(path = "/photo", version = "1")
    public ResponseEntity<ProfileView> setPhoto(
            @RequestHeader(value = HttpHeaders.IF_MATCH, required = false) @Nullable String ifMatch,
            @Valid @RequestBody SetProfilePhotoRequest request) {
        return response(photoService.setCurrentPhoto(
                request.mediaId(),
                ETags.requireVersion(ifMatch)
        ));
    }

    @DeleteMapping(path = "/photo", version = "1")
    public ResponseEntity<ProfileView> clearPhoto(
            @RequestHeader(value = HttpHeaders.IF_MATCH, required = false) @Nullable String ifMatch) {
        return response(photoService.clearCurrentPhoto(ETags.requireVersion(ifMatch)));
    }

    private static ResponseEntity<ProfileView> response(ProfileView view) {
        return ResponseEntity.ok()
                .eTag(ETags.fromVersion(view.version()))
                .body(view);
    }

    public record SetProfilePhotoRequest(@NotNull UUID mediaId) {
    }
}

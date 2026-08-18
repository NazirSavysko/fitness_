package com.fitness.user.web;

import com.fitness.shared.web.ETags;
import com.fitness.user.internal.service.SettingsService;
import com.fitness.user.internal.service.SettingsView;
import org.jspecify.annotations.Nullable;
import org.springframework.http.HttpHeaders;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import tools.jackson.databind.node.ObjectNode;

@RestController
@RequestMapping("/api/{version}/me/settings")
public final class SettingsController {

    private static final String MERGE_PATCH = "application/merge-patch+json";
    private final SettingsService settingsService;

    public SettingsController(SettingsService settingsService) {
        this.settingsService = settingsService;
    }

    @GetMapping(version = "1")
    public ResponseEntity<SettingsView> getSettings() {
        return response(settingsService.getCurrentSettings());
    }

    @PatchMapping(version = "1", consumes = MERGE_PATCH)
    public ResponseEntity<SettingsView> patchSettings(
            @RequestHeader(value = HttpHeaders.IF_MATCH, required = false) @Nullable String ifMatch,
            @RequestBody ObjectNode document) {
        return response(settingsService.patchCurrentSettings(
                MergePatchMapper.settings(document),
                ETags.requireVersion(ifMatch)
        ));
    }

    private static ResponseEntity<SettingsView> response(SettingsView view) {
        return ResponseEntity.ok()
                .eTag(ETags.fromVersion(view.version()))
                .body(view);
    }
}

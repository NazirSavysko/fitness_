package com.fitness.user.web;

import com.fitness.shared.error.NotFoundException;
import com.fitness.shared.error.ErrorCode;
import com.fitness.shared.validation.NotFutureDate;
import com.fitness.user.internal.service.AddWeightCommand;
import com.fitness.user.internal.service.WeightEntryView;
import com.fitness.user.internal.service.WeightPage;
import com.fitness.user.internal.service.WeightService;
import jakarta.validation.Valid;
import jakarta.validation.constraints.DecimalMax;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;
import java.math.BigDecimal;
import java.net.URI;
import java.time.Instant;
import java.util.UUID;
import org.jspecify.annotations.Nullable;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/{version}/me/weight-measurements")
public final class WeightController {

    private final WeightService weightService;

    public WeightController(WeightService weightService) {
        this.weightService = weightService;
    }

    @PostMapping(version = "1")
    public ResponseEntity<WeightEntryView> addWeight(@Valid @RequestBody AddWeightRequest request) {
        WeightEntryView created = weightService.addCurrentWeight(
                new AddWeightCommand(request.weightKg(), request.measuredAt())
        );
        return ResponseEntity.created(URI.create(
                "/api/v1/me/weight-measurements/" + created.id()
        )).body(created);
    }

    @GetMapping(version = "1")
    public CursorPageResponse<WeightEntryView> listWeights(
            @RequestParam(required = false) @Nullable String cursor,
            @RequestParam(defaultValue = "20") @Min(1) @Max(100) int limit) {
        WeightPage page = weightService.getCurrentWeights(cursor, limit);
        return new CursorPageResponse<>(page.entries(), page.nextCursor(), page.hasMore(), limit);
    }

    @GetMapping(path = "/latest", version = "1")
    public WeightEntryView latestWeight() {
        return weightService.getLatestCurrentWeight().orElseThrow(() ->
                new NotFoundException(ErrorCode.WEIGHT_MEASUREMENT_NOT_FOUND, "No weight measurement exists."));
    }

    @GetMapping(path = "/{measurementId}", version = "1")
    public WeightEntryView getWeight(@PathVariable UUID measurementId) {
        return weightService.getCurrentWeight(measurementId);
    }

    public record AddWeightRequest(
            @NotNull @DecimalMin(value = "0", inclusive = false) @DecimalMax("500") BigDecimal weightKg,
            @Nullable @NotFutureDate Instant measuredAt
    ) {
    }
}

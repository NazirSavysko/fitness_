package com.fitness.admin.web;

import com.fitness.admin.internal.service.AdminMetrics;
import com.fitness.admin.internal.service.AdminMetricsService;
import lombok.RequiredArgsConstructor;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/** The observation numbers of docs/13 §13.1. Cached; the response says when they were taken. */
@RestController
@RequestMapping("/api/{version}/admin/metrics")
@PreAuthorize("hasRole('ADMIN')")
@RequiredArgsConstructor
public class AdminMetricsController {

    private final AdminMetricsService metrics;

    @GetMapping(version = "1")
    public AdminMetrics get() {
        return metrics.current();
    }
}

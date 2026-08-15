package com.fitness.exercise.internal.seed;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.context.annotation.Profile;
import org.springframework.core.Ordered;
import org.springframework.core.annotation.Order;
import org.springframework.stereotype.Component;

@Component
@Profile("exercise-seed")
@Order(Ordered.LOWEST_PRECEDENCE)
@Slf4j
@RequiredArgsConstructor
final class ExerciseSeedRunner implements ApplicationRunner {

    private final ExerciseSeedLoader loader;
    private final ExerciseSeedProperties properties;

    @Override
    public void run(ApplicationArguments arguments) {
        log.info("Starting explicit exercise catalogue seed import from {}", properties.source());
        loader.importCatalogue(properties);
    }
}

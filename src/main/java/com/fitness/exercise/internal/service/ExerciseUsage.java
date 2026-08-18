package com.fitness.exercise.internal.service;

import com.fitness.exercise.spi.ExerciseUsagePort;
import com.fitness.exercise.spi.ExerciseUsageSource;
import java.util.EnumSet;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import org.springframework.stereotype.Component;

/**
 * docs/04 §4.7: an exercise that anything uses is not deleted. This is the whole answer to that
 * question, assembled from every module that can hold a reference into the catalogue.
 *
 * <p>The port used to have a single implementation, in {@code workout}, so it answered for recorded
 * sessions only. Use in a <em>programme</em> was invisible from here and surfaced as a foreign-key
 * violation on the way out — a refused delete, correctly, but reported to the person as a generic
 * conflict rather than "this exercise is in one of your programmes".
 *
 * <p>Ports are injected as a list, so adding a module that references exercises means adding an
 * implementation and nothing else. A module that forgets to contribute one is the failure this
 * cannot catch, which is why {@link #sourcesUsing} names what it found rather than returning a
 * count.
 */
@Component
public class ExerciseUsage {

    private final List<ExerciseUsagePort> ports;

    public ExerciseUsage(List<ExerciseUsagePort> ports) {
        this.ports = List.copyOf(ports);
    }

    /** True when any module reports the exercise in use. */
    public boolean isUsedAnywhere(UUID exerciseId) {
        return ports.stream().anyMatch(port -> port.isUsed(exerciseId));
    }

    /**
     * Every kind of use holding on to this exercise. Empty when nothing refers to it.
     *
     * <p>Every port is asked, even once one has answered yes: a person told only that "something"
     * uses their exercise has to go looking, and the second answer costs one indexed query.
     */
    public Set<ExerciseUsageSource> sourcesUsing(UUID exerciseId) {
        Set<ExerciseUsageSource> sources = EnumSet.noneOf(ExerciseUsageSource.class);
        for (ExerciseUsagePort port : ports) {
            if (port.isUsed(exerciseId)) {
                sources.add(port.source());
            }
        }
        return sources;
    }
}

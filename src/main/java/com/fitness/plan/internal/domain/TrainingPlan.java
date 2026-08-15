package com.fitness.plan.internal.domain;

import jakarta.persistence.CascadeType;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Id;
import jakarta.persistence.OneToMany;
import jakarta.persistence.OrderBy;
import jakarta.persistence.Table;
import jakarta.persistence.Version;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Objects;
import java.util.Optional;
import java.util.UUID;
import java.util.function.Supplier;
import lombok.AccessLevel;
import lombok.Getter;
import org.jspecify.annotations.Nullable;

/**
 * A training programme: the aggregate root of the module.
 *
 * <p>Every structural change goes through this object, which is why ordering can be guaranteed
 * contiguous and why copying is a domain operation rather than field shuffling in a service. A
 * copy is always fully independent, down to the last step: a trainer editing a template must never
 * change the programme of a client it was applied to weeks ago (docs/05 §5.3).
 */
@Getter
@Entity
@Table(schema = "plan_data", name = "training_plan")
public class TrainingPlan {

    @Id
    @Column(name = "id", nullable = false, updatable = false)
    private UUID id;

    @Column(name = "owner_user_id", nullable = false)
    private UUID ownerUserId;

    @Column(name = "author_user_id", nullable = false)
    private UUID authorUserId;

    @Column(name = "name", nullable = false, length = 100)
    private String name;

    @Nullable
    @Column(name = "description", length = 1000)
    private String description;

    @Nullable
    @Enumerated(EnumType.STRING)
    @Column(name = "goal", length = 20)
    private PlanGoal goal;

    @Nullable
    @Enumerated(EnumType.STRING)
    @Column(name = "level", length = 20)
    private PlanLevel level;

    @Nullable
    @Column(name = "duration_weeks")
    private Integer durationWeeks;

    @Enumerated(EnumType.STRING)
    @Column(name = "kind", nullable = false, length = 16, updatable = false)
    private PlanKind kind;

    @Enumerated(EnumType.STRING)
    @Column(name = "status", nullable = false, length = 16)
    private PlanStatus status;

    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt;

    @Nullable
    @Version
    @Column(name = "version", nullable = false)
    private Long version;

    @Getter(AccessLevel.NONE)
    @OneToMany(mappedBy = "plan", cascade = CascadeType.ALL, orphanRemoval = true)
    @OrderBy("orderIndex ASC")
    private List<PlanDay> days = new ArrayList<>();

    protected TrainingPlan() {
    }

    private TrainingPlan(
            UUID id, UUID ownerUserId, UUID authorUserId, PlanKind kind, PlanDetails details, Instant now) {
        this.id = Objects.requireNonNull(id, "id");
        this.ownerUserId = Objects.requireNonNull(ownerUserId, "ownerUserId");
        this.authorUserId = Objects.requireNonNull(authorUserId, "authorUserId");
        this.kind = Objects.requireNonNull(kind, "kind");
        this.status = PlanStatus.DRAFT;
        this.createdAt = Objects.requireNonNull(now, "now");
        this.updatedAt = now;
        applyDetails(details);
    }

    public static TrainingPlan create(
            UUID id, UUID ownerUserId, UUID authorUserId, PlanKind kind, PlanDetails details, Instant now) {
        return new TrainingPlan(id, ownerUserId, authorUserId, kind, details, now);
    }

    public void revise(PlanDetails details, Instant now) {
        requireEditable();
        applyDetails(details);
        touch(now);
    }

    public PlanDay addDay(UUID dayId, String dayName, @Nullable String note, Instant now) {
        requireEditable();
        PlanDay day = new PlanDay(dayId, this, dayName, days.size(), note);
        days.add(day);
        OrderedChildren.reindex(days);
        touch(now);
        return day;
    }

    public Optional<PlanDay> day(UUID dayId) {
        return OrderedChildren.byId(days, dayId);
    }

    public boolean removeDay(UUID dayId, Instant now) {
        requireEditable();
        boolean removed = days.removeIf(day -> day.getId().equals(dayId));
        if (removed) {
            OrderedChildren.reindex(days);
            touch(now);
        }
        return removed;
    }

    public boolean reorderDays(List<UUID> requestedOrder, Instant now) {
        requireEditable();
        boolean reordered = OrderedChildren.reorder(days, requestedOrder);
        if (reordered) {
            touch(now);
        }
        return reordered;
    }

    public Optional<PlanDay> duplicateDay(UUID dayId, Supplier<UUID> identifiers, Instant now) {
        requireEditable();
        return day(dayId).map(source -> {
            PlanDay copy = source.copyFor(this, identifiers);
            days.add(days.indexOf(source) + 1, copy);
            OrderedChildren.reindex(days);
            touch(now);
            return copy;
        });
    }

    /** docs/05 §5.4: a day may be copied in from another programme of the same person. */
    public PlanDay adoptDay(PlanDay source, Supplier<UUID> identifiers, Instant now) {
        requireEditable();
        PlanDay copy = source.copyFor(this, identifiers);
        days.add(copy);
        OrderedChildren.reindex(days);
        touch(now);
        return copy;
    }

    /**
     * A fully independent copy: new identifiers at every level, down to the steps, and never any
     * trace of the programme it came from. Always starts as a draft, never active.
     */
    public TrainingPlan copyFor(
            UUID newId,
            UUID newOwnerUserId,
            UUID newAuthorUserId,
            PlanKind newKind,
            PlanDetails newDetails,
            Supplier<UUID> identifiers,
            Instant now
    ) {
        TrainingPlan copy = new TrainingPlan(
                newId, newOwnerUserId, newAuthorUserId, newKind, newDetails, now);
        for (PlanDay day : days) {
            copy.days.add(day.copyFor(copy, identifiers));
        }
        OrderedChildren.reindex(copy.days);
        return copy;
    }

    public void activate(Instant now) {
        if (kind == PlanKind.TEMPLATE) {
            throw new IllegalStateException("A template has no activity state");
        }
        status.requireTransitionTo(PlanStatus.ACTIVE);
        requireReadyToActivate();
        status = PlanStatus.ACTIVE;
        touch(now);
    }

    public void deactivate(Instant now) {
        status.requireTransitionTo(PlanStatus.INACTIVE);
        status = PlanStatus.INACTIVE;
        touch(now);
    }

    public void archive(Instant now) {
        status.requireTransitionTo(PlanStatus.ARCHIVED);
        status = PlanStatus.ARCHIVED;
        touch(now);
    }

    public void restore(Instant now) {
        status.requireTransitionTo(PlanStatus.INACTIVE);
        status = PlanStatus.INACTIVE;
        touch(now);
    }

    /** docs/14 §14.3: once a workout has been recorded a programme can only be archived. */
    public void requireDeletable(boolean hasAnyWorkout) {
        if (hasAnyWorkout) {
            throw new IllegalStateException("A programme with recorded workouts can only be archived");
        }
    }

    public void requireEditable() {
        if (status.readOnly()) {
            throw new IllegalStateException("An archived programme is read only");
        }
    }

    public void touch(Instant now) {
        Instant candidate = Objects.requireNonNull(now, "now");
        updatedAt = candidate.isBefore(createdAt) ? createdAt : candidate;
    }

    public List<PlanDay> days() {
        return Collections.unmodifiableList(days);
    }

    public PlanDetails details() {
        return new PlanDetails(name, description, goal, level, durationWeeks);
    }

    public long version() {
        return version == null ? 0L : version;
    }

    private void requireReadyToActivate() {
        if (days.isEmpty()) {
            throw new IllegalStateException("A programme without days cannot become active");
        }
        for (PlanDay day : days) {
            if (day.isEmpty()) {
                throw new IllegalStateException("A programme with an empty day cannot become active");
            }
        }
    }

    private void applyDetails(PlanDetails details) {
        Objects.requireNonNull(details, "details");
        this.name = details.name();
        this.description = details.description();
        this.goal = details.goal();
        this.level = details.level();
        this.durationWeeks = details.durationWeeks();
    }

    @Override
    public boolean equals(Object other) {
        return this == other || other instanceof TrainingPlan plan && id != null && id.equals(plan.id);
    }

    @Override
    public int hashCode() {
        return getClass().hashCode();
    }

    @Override
    public String toString() {
        return "TrainingPlan{id=" + id + ", kind=" + kind + ", status=" + status + "}";
    }
}

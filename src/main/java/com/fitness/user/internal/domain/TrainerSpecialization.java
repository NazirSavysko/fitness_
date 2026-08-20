package com.fitness.user.internal.domain;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.util.Objects;
import java.util.UUID;

@Entity
@Table(schema = "user_data", name = "trainer_specialization_catalog")
public class TrainerSpecialization {

    @Id
    @Column(name = "id", nullable = false, updatable = false)
    private UUID id;

    @Column(name = "code", nullable = false, unique = true, length = 64, updatable = false)
    private String code;

    @Column(name = "name", nullable = false, length = 100)
    private String name;

    @Column(name = "active", nullable = false)
    private boolean active;

    @Column(name = "sort_order", nullable = false)
    private int sortOrder;

    protected TrainerSpecialization() {
    }

    /**
     * A new entry in the catalogue, created by an administrator (docs/13 §13.1).
     *
     * <p>The code is fixed at creation and never changes: trainer profiles and the directory filter
     * key on it, and renaming a code silently detaches every profile that used it.
     */
    public TrainerSpecialization(UUID id, String code, String name, int sortOrder) {
        this.id = Objects.requireNonNull(id, "id");
        this.code = Objects.requireNonNull(code, "code");
        this.name = Objects.requireNonNull(name, "name");
        this.sortOrder = sortOrder;
        this.active = true;
    }

    /**
     * Everything an administrator may change afterwards.
     *
     * <p>Deactivating rather than deleting, for the same reason the exercise catalogue hides rather
     * than deletes: a specialisation somebody selected two years ago still has to render on their
     * profile.
     */
    public void revise(String name, int sortOrder, boolean active) {
        this.name = Objects.requireNonNull(name, "name");
        this.sortOrder = sortOrder;
        this.active = active;
    }

    public UUID id() {
        return id;
    }

    public String code() {
        return code;
    }

    public String name() {
        return name;
    }

    public boolean active() {
        return active;
    }

    public int sortOrder() {
        return sortOrder;
    }
}

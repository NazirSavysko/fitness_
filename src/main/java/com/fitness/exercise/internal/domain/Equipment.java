package com.fitness.exercise.internal.domain;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.util.Objects;
import java.util.UUID;
import lombok.Getter;

@Getter
@Entity
@Table(schema = "exercise_data", name = "equipment")
public class Equipment {

    @Id
    @Column(name = "id", nullable = false, updatable = false)
    private UUID id;

    @Column(name = "code", nullable = false, length = 64, unique = true)
    private String code;

    @Column(name = "name", nullable = false, length = 120)
    private String name;

    @Column(name = "active", nullable = false)
    private boolean active;

    @Column(name = "order_index", nullable = false)
    private int orderIndex;

    protected Equipment() {
    }

    public Equipment(UUID id, String code, String name, int orderIndex) {
        this.id = Objects.requireNonNull(id, "id");
        this.code = requireText(code, "code");
        this.name = requireText(name, "name");
        if (orderIndex < 0) {
            throw new IllegalArgumentException("orderIndex must be non-negative");
        }
        this.orderIndex = orderIndex;
        this.active = true;
    }

    public void revise(String name, int orderIndex, boolean active) {
        this.name = requireText(name, "name");
        if (orderIndex < 0) {
            throw new IllegalArgumentException("orderIndex must be non-negative");
        }
        this.orderIndex = orderIndex;
        this.active = active;
    }

    private static String requireText(String value, String field) {
        String candidate = Objects.requireNonNull(value, field).trim();
        if (candidate.isEmpty()) {
            throw new IllegalArgumentException(field + " must not be blank");
        }
        return candidate;
    }

    @Override
    public boolean equals(Object other) {
        return this == other || other instanceof Equipment item && id != null && id.equals(item.id);
    }

    @Override
    public int hashCode() {
        return getClass().hashCode();
    }

    @Override
    public String toString() {
        return "Equipment{id=" + id + ", code='" + code + "'}";
    }
}

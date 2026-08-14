package com.fitness.user.internal.domain;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;
import java.util.Objects;
import java.util.UUID;
import org.hibernate.annotations.UuidGenerator;
import org.jspecify.annotations.Nullable;

@Entity
@Table(schema = "user_data", name = "trainer_link")
public class TrainerLink {

    @Id
    @UuidGenerator(style = UuidGenerator.Style.VERSION_7)
    @Column(name = "id", nullable = false, updatable = false)
    private UUID id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "trainer_user_id", nullable = false, updatable = false)
    private TrainerProfile trainerProfile;

    @Column(name = "url", nullable = false, length = 2048)
    private String url;

    @Nullable
    @Column(name = "title", length = 120)
    private String title;

    @Column(name = "sort_order", nullable = false)
    private int sortOrder;

    protected TrainerLink() {
    }

    TrainerLink(
            TrainerProfile trainerProfile,
            String url,
            @Nullable String title,
            int sortOrder
    ) {
        this.trainerProfile = Objects.requireNonNull(trainerProfile, "trainerProfile");
        this.url = Objects.requireNonNull(url, "url");
        this.title = title;
        this.sortOrder = sortOrder;
    }

    public UUID id() {
        return id;
    }

    public String url() {
        return url;
    }

    public @Nullable String title() {
        return title;
    }

    public int sortOrder() {
        return sortOrder;
    }
}

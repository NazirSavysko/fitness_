package com.fitness.user.internal.domain;

import jakarta.persistence.CascadeType;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.JoinTable;
import jakarta.persistence.ManyToMany;
import jakarta.persistence.OneToMany;
import jakarta.persistence.OrderBy;
import jakarta.persistence.Table;
import jakarta.persistence.Version;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Collection;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Objects;
import java.util.Set;
import java.util.UUID;
import org.jspecify.annotations.Nullable;

@Entity
@Table(schema = "user_data", name = "trainer_profile")
public class TrainerProfile {

    @Id
    @Column(name = "user_id", nullable = false, updatable = false)
    private UUID userId;

    @Nullable
    @Column(name = "about", length = 2000)
    private String about;

    @Nullable
    @Column(name = "experience_years")
    private Integer experienceYears;

    @Nullable
    @Column(name = "education", length = 2000)
    private String education;

    @Column(name = "accepting_clients", nullable = false)
    private boolean acceptingClients;

    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt;

    @Nullable
    @Version
    @Column(name = "version", nullable = false)
    private Long version;

    @ManyToMany(fetch = FetchType.LAZY)
    @JoinTable(
            schema = "user_data",
            name = "trainer_profile_specialization",
            joinColumns = @JoinColumn(name = "trainer_user_id"),
            inverseJoinColumns = @JoinColumn(name = "specialization_id")
    )
    @OrderBy("sortOrder ASC, id ASC")
    private Set<TrainerSpecialization> specializations = new LinkedHashSet<>();

    @OneToMany(
            mappedBy = "trainerProfile",
            fetch = FetchType.LAZY,
            cascade = CascadeType.ALL,
            orphanRemoval = true
    )
    @OrderBy("sortOrder ASC, id ASC")
    private List<TrainerLink> links = new ArrayList<>();

    protected TrainerProfile() {
    }

    public TrainerProfile(
            UUID userId,
            @Nullable String about,
            @Nullable Integer experienceYears,
            @Nullable String education,
            boolean acceptingClients,
            Instant now
    ) {
        this.userId = Objects.requireNonNull(userId, "userId");
        this.about = about;
        this.experienceYears = experienceYears;
        this.education = education;
        this.acceptingClients = acceptingClients;
        this.createdAt = Objects.requireNonNull(now, "now");
        this.updatedAt = now;
    }

    public void updateDetails(
            @Nullable String about,
            @Nullable Integer experienceYears,
            @Nullable String education,
            boolean acceptingClients,
            Instant now
    ) {
        this.about = about;
        this.experienceYears = experienceYears;
        this.education = education;
        this.acceptingClients = acceptingClients;
        Instant candidate = Objects.requireNonNull(now, "now");
        this.updatedAt = candidate.isBefore(createdAt) ? createdAt : candidate;
    }

    public void replaceSpecializations(Collection<TrainerSpecialization> replacements) {
        specializations.clear();
        specializations.addAll(replacements);
    }

    public void replaceLinks(Collection<LinkValue> replacements) {
        links.clear();
        int sortOrder = 0;
        for (LinkValue replacement : replacements) {
            links.add(new TrainerLink(this, replacement.url(), replacement.title(), sortOrder++));
        }
    }

    public UUID userId() {
        return userId;
    }

    public @Nullable String about() {
        return about;
    }

    public @Nullable Integer experienceYears() {
        return experienceYears;
    }

    public @Nullable String education() {
        return education;
    }

    public boolean acceptingClients() {
        return acceptingClients;
    }

    public Instant createdAt() {
        return createdAt;
    }

    public Instant updatedAt() {
        return updatedAt;
    }

    public long version() {
        return version == null ? 0L : version;
    }

    public Set<TrainerSpecialization> specializations() {
        return Set.copyOf(specializations);
    }

    public List<TrainerLink> links() {
        return List.copyOf(links);
    }

    public record LinkValue(String url, @Nullable String title) {
    }
}

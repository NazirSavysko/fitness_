package com.fitness.user.internal.repository;

import com.fitness.user.internal.domain.TrainerProfile;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;

public interface TrainerProfileRepository extends JpaRepository<TrainerProfile, UUID> {
}

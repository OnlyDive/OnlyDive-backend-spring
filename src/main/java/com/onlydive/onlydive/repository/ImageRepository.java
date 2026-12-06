package com.onlydive.onlydive.repository;

import com.onlydive.onlydive.model.Image;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface ImageRepository extends JpaRepository<Image, Long> {
    Optional<Image> findByUuid(UUID uuid);
}

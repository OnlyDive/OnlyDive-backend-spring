package com.onlydive.onlydive.repository;

import com.onlydive.onlydive.model.User;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

@Repository
public interface UserRepository extends JpaRepository<User, Long> {
    Optional<User> findByUsername(String username);
    List<User> findByUsernameOrEmail(String username, String email);
    Optional<User> findByUuid(UUID uuid);
    /** the user whose profile or cover photo this image is */
    Optional<User> findByAvatarUuidOrCoverUuid(UUID avatarUuid, UUID coverUuid);


}

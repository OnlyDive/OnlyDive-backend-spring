package com.onlydive.onlydive.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import lombok.Builder;
import org.springframework.lang.Nullable;

import java.util.UUID;

@Builder
public record UserDto (
        @NotNull UUID uuid,
        @NotBlank String firstName,
        @NotBlank String lastName,
        @Nullable String licence,
        @Nullable boolean active,
        String username,
        @Nullable String bio,
        @Nullable UUID avatarUuid,
        @Nullable UUID coverUuid
) {}
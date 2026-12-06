package com.onlydive.onlydive.dto;

import jakarta.validation.constraints.NotBlank;
import lombok.Builder;

@Builder
public record RefreshTokenDto (
    @NotBlank String refreshToken,
    @NotBlank String username
) {}


package com.onlydive.onlydive.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import lombok.Builder;
import java.util.Date;

@Builder
public record AuthDto (
        @NotBlank String jwtToken,
        @NotBlank String refreshToken,
        @NotBlank String user,
        @NotNull Date expires
) {}
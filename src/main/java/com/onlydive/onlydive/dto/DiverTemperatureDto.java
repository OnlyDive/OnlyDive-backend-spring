package com.onlydive.onlydive.dto;

import java.time.Instant;

/** a water temperature a diver reported in a comment on the spot; depth is null for a surface reading */
public record DiverTemperatureDto(
        Double temperature,
        Double depth,
        String username,
        Instant reportedAt
) {}

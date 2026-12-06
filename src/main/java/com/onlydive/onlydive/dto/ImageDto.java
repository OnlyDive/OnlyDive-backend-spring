package com.onlydive.onlydive.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;

import java.util.UUID;

public record ImageDto(
        @NotNull UUID uuid,
        @NotBlank String name,
        @NotBlank String type,
        @NotNull String filePath) {}
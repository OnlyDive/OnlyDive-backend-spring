package com.onlydive.onlydive.dto;


import jakarta.validation.constraints.NotBlank;
import lombok.Builder;

@Builder
public record PermissionDto (
    @NotBlank String username
){}

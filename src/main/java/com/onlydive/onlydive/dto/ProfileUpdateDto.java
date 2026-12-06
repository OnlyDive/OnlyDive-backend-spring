package com.onlydive.onlydive.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import org.springframework.lang.Nullable;

/** what a user can change on their own profile; licence is a LicenceEnum name or empty for none */
public record ProfileUpdateDto(
        @NotBlank @Size(max = 50) String firstName,
        @NotBlank @Size(max = 50) String lastName,
        @Nullable @Size(max = 500) String bio,
        @Nullable String licence
) {}

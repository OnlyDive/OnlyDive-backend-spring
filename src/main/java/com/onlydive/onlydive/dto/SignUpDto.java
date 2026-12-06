package com.onlydive.onlydive.dto;

import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import lombok.Builder;

@Builder
public record SignUpDto (
        @Email @NotBlank(message = "Email is required") String email,
        @NotBlank(message = "Username is required") String username,
        @NotBlank(message = "First Name is required") String firstName,
        @NotBlank(message = "Last Name is required") String lastName,
        @NotBlank(message = "Password is required")
        @Pattern(regexp = "(?=.*[a-z])(?=.*[A-Z])(?=.*[0-9]).{6,}$",
                message = "Password must have at least 6 characters, a lowercase letter, an uppercase letter and a digit")
        String password
) {}

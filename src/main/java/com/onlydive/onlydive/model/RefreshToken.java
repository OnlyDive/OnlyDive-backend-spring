package com.onlydive.onlydive.model;

import jakarta.persistence.*;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import lombok.*;

import java.time.Instant;

@Data
@AllArgsConstructor
@NoArgsConstructor
@Entity
@Builder
public class RefreshToken {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @NotBlank
    private String token;

    @NotNull
    private Instant createdDate;

    @ToString.Exclude

    @EqualsAndHashCode.Exclude

    @ManyToOne(fetch = FetchType.LAZY)
    @NotNull
    private User user;
}

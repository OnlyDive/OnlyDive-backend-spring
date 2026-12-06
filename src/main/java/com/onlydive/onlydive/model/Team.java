package com.onlydive.onlydive.model;

import com.onlydive.onlydive.converter.UUIDConverter;
import jakarta.persistence.*;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import lombok.EqualsAndHashCode;
import lombok.ToString;
import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;
import org.springframework.lang.Nullable;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

@Data
@AllArgsConstructor
@NoArgsConstructor
@Entity
public class Team {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(unique = true)
    @NotNull
    @Convert(converter = UUIDConverter.class)
    private UUID uuid;

    @Column(nullable = false)
    @NotBlank
    private String name;

    @ToString.Exclude

    @EqualsAndHashCode.Exclude

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(nullable = false, updatable = false)
    private User owner;

    @Min(0)
    @NotNull
    private Integer membersLimit;

    @NotNull
    private Float averageMemberLicence;

    @ToString.Exclude

    @EqualsAndHashCode.Exclude

    @ManyToMany(fetch = FetchType.LAZY)
    private List<User> members;

    @NotNull
    private Instant lastActivity;

    @Nullable
    private Instant eventDate;
}

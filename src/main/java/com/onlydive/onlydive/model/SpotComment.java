package com.onlydive.onlydive.model;

import com.onlydive.onlydive.converter.UUIDConverter;
import jakarta.persistence.*;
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

@Entity
@AllArgsConstructor
@NoArgsConstructor
@Data
public class SpotComment {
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

    @Lob
    @Column(columnDefinition = "TEXT")
    @Nullable
    private String description;

    @ToString.Exclude

    @EqualsAndHashCode.Exclude

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    private Spot spot;

    @ToString.Exclude

    @EqualsAndHashCode.Exclude

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    private User user;

    @NotNull
    private Instant creationDate;

    /** water temperature the diver read at the surface, in °C (optional) */
    @Nullable
    private Double surfaceTemperature;

    /** water temperature the diver read at temperatureDepth, in °C (optional) */
    @Nullable
    private Double depthTemperature;

    /** depth in metres where depthTemperature was read */
    @Nullable
    private Double temperatureDepth;

    @ToString.Exclude

    @EqualsAndHashCode.Exclude

    @OneToMany(fetch = FetchType.LAZY,cascade = CascadeType.ALL)
    private List<Image> images;
}

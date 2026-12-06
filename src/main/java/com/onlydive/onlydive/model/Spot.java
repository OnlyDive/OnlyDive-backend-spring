package com.onlydive.onlydive.model;

import com.onlydive.onlydive.converter.UUIDConverter;
import jakarta.persistence.*;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import lombok.EqualsAndHashCode;
import lombok.ToString;
import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

@Entity
@Data
@AllArgsConstructor
@NoArgsConstructor
public class Spot {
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

    @Column(nullable = false)
    @NotNull
    private Double latitude;

    @Column(nullable = false)
    @NotNull
    private Double longitude;

    @ToString.Exclude

    @EqualsAndHashCode.Exclude

    @OneToMany(mappedBy = "spot", orphanRemoval = true, cascade = CascadeType.ALL)
    private List<SpotComment> comments;

    @ToString.Exclude

    @EqualsAndHashCode.Exclude

    @ManyToOne
    private User creator;

    @NotNull
    private Instant creationDate;

    // ---- details; filled in automatically from OpenStreetMap / Wikidata where possible ----
    // enums are stored as VARCHAR (not a MySQL ENUM column), so new values need no migration

    @Enumerated(EnumType.STRING)
    @JdbcTypeCode(SqlTypes.VARCHAR)
    @Column(length = 20)
    private SiteTypeEnum siteType;

    @Enumerated(EnumType.STRING)
    @JdbcTypeCode(SqlTypes.VARCHAR)
    @Column(length = 10)
    private WaterTypeEnum waterType;

    @Enumerated(EnumType.STRING)
    @JdbcTypeCode(SqlTypes.VARCHAR)
    @Column(length = 10)
    private EntryTypeEnum entryType;

    /** metres */
    private Double maxDepth;

    @Enumerated(EnumType.STRING)
    @JdbcTypeCode(SqlTypes.VARCHAR)
    @Column(length = 32)
    private LicenceEnum recommendedLicence;

    @Column(columnDefinition = "TEXT")
    private String description;

    /** e.g. "gmina Krasnopol, powiat sejneński, województwo podlaskie" */
    private String region;

}

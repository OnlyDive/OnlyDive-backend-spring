package com.onlydive.onlydive.model;

import com.onlydive.onlydive.converter.UUIDConverter;
import jakarta.persistence.*;
import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import lombok.EqualsAndHashCode;
import lombok.ToString;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;
import org.springframework.lang.Nullable;
import org.springframework.security.core.GrantedAuthority;
import org.springframework.security.core.userdetails.UserDetails;

import java.time.Instant;
import java.util.Collection;
import java.util.List;
import java.util.UUID;

@Data
@AllArgsConstructor
@NoArgsConstructor
@Entity
@Builder
public class User implements UserDetails {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(unique = true)
    @NotNull
    @Convert(converter = UUIDConverter.class)
    private UUID uuid;

    @Column(nullable = false)
    @NotBlank
    private String firstName;

    @Column(nullable = false)
    @NotBlank
    private String lastName;

    @Nullable
    @Enumerated(EnumType.STRING)
    @org.hibernate.annotations.JdbcTypeCode(org.hibernate.type.SqlTypes.VARCHAR)
    @Column(length = 32)
    private LicenceEnum licence;

    @Lob
    @Column(columnDefinition = "TEXT")
    @Nullable
    private String bio;

    @Column(unique = true, nullable = false)
    @Email
    @NotBlank
    private String email;

    @Column(unique = true, nullable = false)
    @NotBlank
    private String username;

    @NotNull
    @ToString.Exclude
    private String password;

    @NotNull
    private Instant created;

    @NotNull
    private boolean active;

    /** profile photo, shown instead of the initials */
    @Nullable
    @ToString.Exclude
    @EqualsAndHashCode.Exclude
    @OneToOne(fetch = FetchType.LAZY)
    private Image avatar;

    /** wide photo at the top of the profile */
    @Nullable
    @ToString.Exclude
    @EqualsAndHashCode.Exclude
    @OneToOne(fetch = FetchType.LAZY)
    private Image cover;

    @ToString.Exclude

    @EqualsAndHashCode.Exclude

    @OneToMany(mappedBy = "user", fetch = FetchType.LAZY)
    private List<SpotComment> comments;

    @ToString.Exclude

    @EqualsAndHashCode.Exclude

    @OneToMany(mappedBy = "creator", fetch = FetchType.LAZY)
    private List<Spot> spots;

    @Override
    public Collection<? extends GrantedAuthority> getAuthorities() {
        return List.of();
    }

}

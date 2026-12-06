package com.onlydive.onlydive.dto;

import com.onlydive.onlydive.model.EntryTypeEnum;
import com.onlydive.onlydive.model.LicenceEnum;
import com.onlydive.onlydive.model.SiteTypeEnum;
import com.onlydive.onlydive.model.WaterTypeEnum;
import com.onlydive.onlydive.validator.GroupsValidator;
import jakarta.validation.constraints.*;
import jakarta.validation.groups.Default;

import java.time.Instant;
import java.util.UUID;

public record SpotDto (
        @NotNull @Null(groups = GroupsValidator.CreateSpot.class) UUID uuid,
        @NotBlank(groups = {Default.class, GroupsValidator.CreateSpot.class, GroupsValidator.UpdateSpot.class})
        @Size(max = 100, groups = {Default.class, GroupsValidator.CreateSpot.class, GroupsValidator.UpdateSpot.class}) String name,
        @NotNull(groups = {Default.class, GroupsValidator.CreateSpot.class, GroupsValidator.UpdateSpot.class})
        @DecimalMin(value = "-180", groups = {Default.class, GroupsValidator.CreateSpot.class, GroupsValidator.UpdateSpot.class})
        @DecimalMax(value = "180", groups = {Default.class, GroupsValidator.CreateSpot.class, GroupsValidator.UpdateSpot.class}) Double longitude,
        @NotNull(groups = {Default.class, GroupsValidator.CreateSpot.class, GroupsValidator.UpdateSpot.class})
        @DecimalMin(value = "-90", groups = {Default.class, GroupsValidator.CreateSpot.class, GroupsValidator.UpdateSpot.class})
        @DecimalMax(value = "90", groups = {Default.class, GroupsValidator.CreateSpot.class, GroupsValidator.UpdateSpot.class}) Double latitude,
        @Min(0) @Max(groups = GroupsValidator.CreateSpot.class, value = 0) Long commentCount,
        @NotNull @Null(groups = GroupsValidator.CreateSpot.class) String creatorUsername,
        @NotNull @Null(groups = GroupsValidator.CreateSpot.class) Instant creationDate,

        // details, all optional
        SiteTypeEnum siteType,
        WaterTypeEnum waterType,
        EntryTypeEnum entryType,
        @DecimalMin(value = "0", message = "Max depth can't be negative",
                groups = {Default.class, GroupsValidator.CreateSpot.class, GroupsValidator.UpdateSpot.class})
        @DecimalMax(value = "400", message = "Max depth must be at most 400 m",
                groups = {Default.class, GroupsValidator.CreateSpot.class, GroupsValidator.UpdateSpot.class}) Double maxDepth,
        LicenceEnum recommendedLicence,
        @Size(max = 2000, message = "Description can have at most 2000 characters",
                groups = {Default.class, GroupsValidator.CreateSpot.class, GroupsValidator.UpdateSpot.class}) String description,
        @Size(max = 255, groups = {Default.class, GroupsValidator.CreateSpot.class, GroupsValidator.UpdateSpot.class}) String region
) {}

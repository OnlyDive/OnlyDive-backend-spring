package com.onlydive.onlydive.dto;

import com.onlydive.onlydive.validator.GroupsValidator;
import jakarta.validation.constraints.DecimalMax;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Null;
import jakarta.validation.groups.Default;
import lombok.Builder;
import org.springframework.lang.Nullable;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

@Builder
public record SpotCommentDto (
        @NotNull @Null(groups = GroupsValidator.CreateSpotComment.class) UUID uuid,
        @NotNull(groups = {Default.class, GroupsValidator.CreateSpotComment.class}) String name,
        @Nullable String description,
        @NotNull(groups = {Default.class, GroupsValidator.CreateSpotComment.class}) UUID spotUuid,
        @NotNull @Null(groups = GroupsValidator.CreateSpotComment.class) String username,
        @NotNull @Null(groups = GroupsValidator.CreateSpotComment.class) Instant creationDate,
        @NotNull List<ImageDto>images,
        @Nullable @DecimalMin(value = "-2", groups = {Default.class, GroupsValidator.CreateSpotComment.class})
        @DecimalMax(value = "40", groups = {Default.class, GroupsValidator.CreateSpotComment.class}) Double surfaceTemperature,
        @Nullable @DecimalMin(value = "-2", groups = {Default.class, GroupsValidator.CreateSpotComment.class})
        @DecimalMax(value = "40", groups = {Default.class, GroupsValidator.CreateSpotComment.class}) Double depthTemperature,
        @Nullable @DecimalMin(value = "0", groups = {Default.class, GroupsValidator.CreateSpotComment.class})
        @DecimalMax(value = "350", groups = {Default.class, GroupsValidator.CreateSpotComment.class}) Double temperatureDepth,
        /** the author's profile photo, filled in by the server */
        @Nullable UUID userAvatarUuid
) {
}

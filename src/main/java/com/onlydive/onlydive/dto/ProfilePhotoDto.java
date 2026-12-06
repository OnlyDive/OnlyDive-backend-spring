package com.onlydive.onlydive.dto;

import org.springframework.lang.Nullable;

import java.util.UUID;

/** an uploaded image to use as the profile or cover photo; null removes the current one */
public record ProfilePhotoDto(@Nullable UUID imageUuid) {}

package com.onlydive.onlydive.dto;

import com.onlydive.onlydive.model.SiteTypeEnum;
import com.onlydive.onlydive.model.WaterTypeEnum;

import java.util.List;

/**
 * Suggested details for a point on the map. Every field may be null when the
 * open data has nothing for that place; the user can always correct them.
 * onWater: true when the point is on or next to water, false when it is not,
 * null when the map data could not be checked.
 */
public record SpotLookupDto(
        Boolean onWater,
        String suggestedName,
        SiteTypeEnum siteType,
        WaterTypeEnum waterType,
        Double maxDepth,
        String region,
        List<String> sources
) {}

package com.onlydive.onlydive.dto;

/**
 * Latest water temperature near a spot. temperature is null when no source has
 * a reading close enough; note then says why. estimated is true when temperature
 * is not a measurement but an estimate from recent air temperatures (note still says
 * why nothing was measured). reportedSurface and reportedDepth are the newest diver
 * readings from the spot's comments, when they are recent enough to still mean something.
 */
public record WaterTemperatureDto(
        Double temperature,
        String measuredAt,
        String source,
        String place,
        Double distanceKm,
        String note,
        boolean estimated,
        DiverTemperatureDto reportedSurface,
        DiverTemperatureDto reportedDepth
) {
    public WaterTemperatureDto(Double temperature, String measuredAt, String source, String place, Double distanceKm, String note) {
        this(temperature, measuredAt, source, place, distanceKm, note, false, null, null);
    }

    public WaterTemperatureDto withReported(DiverTemperatureDto surface, DiverTemperatureDto depth) {
        return new WaterTemperatureDto(temperature, measuredAt, source, place, distanceKm, note, estimated, surface, depth);
    }
}

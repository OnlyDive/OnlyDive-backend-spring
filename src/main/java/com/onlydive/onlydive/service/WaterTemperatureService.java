package com.onlydive.onlydive.service;

import com.fasterxml.jackson.databind.JsonNode;
import com.onlydive.onlydive.dto.DiverTemperatureDto;
import com.onlydive.onlydive.dto.WaterTemperatureDto;
import com.onlydive.onlydive.model.SpotComment;
import com.onlydive.onlydive.repository.SpotCommentRepository;
import org.springframework.data.domain.PageRequest;
import com.onlydive.onlydive.model.SiteTypeEnum;
import com.onlydive.onlydive.model.Spot;
import com.onlydive.onlydive.model.WaterTypeEnum;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;

import java.net.URI;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Current water temperature near a spot:
 * the Baltic from Open-Meteo Marine (sea surface temperature),
 * lakes and rivers from the nearest IMGW hydrological station that measures water temperature.
 * Without a measurement it estimates the surface temperature from the air temperatures of the
 * last weeks (Open-Meteo). Recent diver reports from the spot's comments are attached
 * separately and never replace the measurement or the estimate.
 */
@Service
@RequiredArgsConstructor
@Slf4j
public class WaterTemperatureService {

    private static final long CACHE_MILLIS = 60 * 60 * 1000;      // one hour
    private static final double MAX_STATION_KM = 30;
    /** for a lake, a river station counts only when it is this close */
    private static final double NEAR_RIVER_KM = 10;

    /**
     * diver reports older than this are not shown: the surface follows the weather within days,
     * below the thermocline the water changes much more slowly
     */
    private static final Duration SURFACE_REPORT_MAX_AGE = Duration.ofDays(3);
    private static final Duration DEPTH_REPORT_MAX_AGE = Duration.ofDays(14);

    /**
     * how many days the water lags behind the air (time constant of the smoothing) and how much
     * warmer it stays; fitted to fresh IMGW readings from 24 lakes and 21 rivers (5 December 2026,
     * lakes 0-5 °C, rivers 0-6 °C): about ±2 °C for lakes and ±1.2 °C for rivers, the rest depends
     * on how deep the lake is, which the air cannot tell
     */
    private static final double LAKE_LAG_DAYS = 10, RIVER_LAG_DAYS = 5;
    private static final double LAKE_OFFSET = 1, RIVER_OFFSET = 2.5;
    /** a station reading older than this says nothing about today (some lake stations stop in autumn) */
    private static final Duration MAX_READING_AGE = Duration.ofDays(3);

    private final OpenDataClient openData;
    private final SpotCommentRepository comments;
    private final Map<String, Cached<WaterTemperatureDto>> bySpot = new ConcurrentHashMap<>();
    private volatile Cached<JsonNode> imgwStations;

    private record Cached<T>(T value, long at) {
        boolean fresh() { return System.currentTimeMillis() - at < CACHE_MILLIS; }
    }

    public WaterTemperatureDto forSpot(Spot spot) {
        String key = spot.getUuid() + "|" + spot.getLatitude() + "|" + spot.getLongitude() + "|" + spot.getWaterType();
        Reports reports = latestReports(spot);
        Cached<WaterTemperatureDto> cached = bySpot.get(key);
        if (cached != null && cached.fresh()) return cached.value().withReported(reports.surface(), reports.depth());

        boolean sea = spot.getWaterType() == WaterTypeEnum.SALT || spot.getSiteType() == SiteTypeEnum.SEA;
        WaterTemperatureDto result = sea ? fromOpenMeteo(spot) : fromImgw(spot);
        if (result.temperature() == null && !sea) {
            WaterTemperatureDto estimate = estimateFromAir(spot, result.note());
            if (estimate != null) result = estimate;
        }
        if (result.temperature() != null) bySpot.put(key, new Cached<>(result, System.currentTimeMillis()));
        return result.withReported(reports.surface(), reports.depth());
    }

    private record Reports(DiverTemperatureDto surface, DiverTemperatureDto depth) {}

    /**
     * the newest surface reading from the last few days and the newest reading at depth from the
     * last two weeks; they may come from different comments
     */
    private Reports latestReports(Spot spot) {
        Instant now = Instant.now();
        List<SpotComment> found = comments.findTemperatureReports(spot, now.minus(DEPTH_REPORT_MAX_AGE), PageRequest.of(0, 50));
        DiverTemperatureDto surface = null, depth = null;
        for (SpotComment c : found) {
            if (surface == null && c.getSurfaceTemperature() != null && c.getCreationDate().isAfter(now.minus(SURFACE_REPORT_MAX_AGE)))
                surface = new DiverTemperatureDto(c.getSurfaceTemperature(), null, c.getUser().getUsername(), c.getCreationDate());
            if (depth == null && c.getDepthTemperature() != null)
                depth = new DiverTemperatureDto(c.getDepthTemperature(), c.getTemperatureDepth(), c.getUser().getUsername(), c.getCreationDate());
        }
        return new Reports(surface, depth);
    }

    /**
     * Surface water follows the air with a delay: an exponentially weighted mean of the daily
     * mean air temperature over the last 92 days (newer days weigh more), plus an offset because
     * water keeps the warmth of sunny days. Accurate to a few degrees only, so it is rounded to
     * whole degrees and marked as an estimate. Ice keeps the surface near 0 °C, never below.
     */
    private WaterTemperatureDto estimateFromAir(Spot spot, String whyNotMeasured) {
        URI uri = URI.create(String.format(Locale.ROOT,
                "https://api.open-meteo.com/v1/forecast?latitude=%.4f&longitude=%.4f&daily=temperature_2m_mean"
                        + "&past_days=92&forecast_days=1&timezone=Europe%%2FWarsaw",
                spot.getLatitude(), spot.getLongitude()));
        try {
            JsonNode daily = openData.get(uri).path("daily");
            JsonNode days = daily.path("time"), temps = daily.path("temperature_2m_mean");
            LocalDate today = LocalDate.now(ZoneId.of("Europe/Warsaw"));
            boolean river = spot.getSiteType() == SiteTypeEnum.RIVER;
            double lag = river ? RIVER_LAG_DAYS : LAKE_LAG_DAYS;
            double sum = 0, weights = 0;
            for (int i = 0; i < days.size() && i < temps.size(); i++) {
                if (!temps.get(i).isNumber()) continue;
                long age = Duration.between(LocalDate.parse(days.get(i).asText()).atStartOfDay(), today.atStartOfDay()).toDays();
                if (age < 0) continue;   // forecast days
                double w = Math.exp(-age / lag);
                sum += w * temps.get(i).asDouble();
                weights += w;
            }
            if (weights == 0) return null;
            double estimate = Math.round(Math.min(28, Math.max(0.5, sum / weights + (river ? RIVER_OFFSET : LAKE_OFFSET))));
            return new WaterTemperatureDto(estimate, today.toString(), "Open-Meteo", null, null,
                    whyNotMeasured, true, null, null);
        } catch (Exception e) {
            log.warn("Open-Meteo air temperature request failed: {}", e.getMessage());
            return null;
        }
    }

    private WaterTemperatureDto fromOpenMeteo(Spot spot) {
        URI uri = URI.create(String.format(Locale.ROOT,
                "https://marine-api.open-meteo.com/v1/marine?latitude=%.4f&longitude=%.4f&current=sea_surface_temperature&timezone=Europe%%2FWarsaw",
                spot.getLatitude(), spot.getLongitude()));
        try {
            JsonNode current = openData.get(uri).path("current");
            JsonNode t = current.path("sea_surface_temperature");
            if (t.isNumber())
                return new WaterTemperatureDto(t.asDouble(), current.path("time").asText(null).replace('T', ' '),
                        "Open-Meteo", "sea surface", null, null);
        } catch (Exception e) {
            log.warn("Open-Meteo request failed: {}", e.getMessage());
        }
        return new WaterTemperatureDto(null, null, "Open-Meteo", null, null, "No sea temperature for this point");
    }

    private WaterTemperatureDto fromImgw(Spot spot) {
        JsonNode stations = imgwStations();
        if (stations == null)
            return new WaterTemperatureDto(null, null, "IMGW", null, null, "IMGW data is unavailable right now");

        // a river far away says little about a lake: still water prefers stations on lakes and reservoirs
        boolean stillWater = spot.getSiteType() != null && spot.getSiteType() != SiteTypeEnum.RIVER;
        JsonNode best = null;
        double bestKm = Double.MAX_VALUE;
        for (JsonNode s : stations) {
            if (s.path("temperatura_wody").isNull() || s.path("temperatura_wody").asText("").isBlank()) continue;
            if (!recent(s.path("temperatura_wody_data_pomiaru").asText(null))) continue;
            try {
                double km = distanceKm(spot.getLatitude(), spot.getLongitude(),
                        Double.parseDouble(s.path("lat").asText()), Double.parseDouble(s.path("lon").asText()));
                String water = s.path("rzeka").asText("").toLowerCase(Locale.ROOT);
                boolean onLake = water.startsWith("jez") || water.startsWith("zb") || water.startsWith("zal");
                double limit = !stillWater || onLake ? MAX_STATION_KM : NEAR_RIVER_KM;
                if (km <= limit && km < bestKm) {
                    bestKm = km;
                    best = s;
                }
            } catch (NumberFormatException ignored) {
                // station without coordinates
            }
        }
        if (best == null)
            return new WaterTemperatureDto(null, null, "IMGW", null, null,
                    "No IMGW station measuring water temperature nearby");

        String place = best.path("stacja").asText("") + " (" + best.path("rzeka").asText("") + ")";
        return new WaterTemperatureDto(
                Double.parseDouble(best.path("temperatura_wody").asText().replace(',', '.')),
                best.path("temperatura_wody_data_pomiaru").asText(null),
                "IMGW", place, Math.round(bestKm * 10) / 10.0, null);
    }

    /** "2026-12-05 06:00:00" in Polish time, no older than MAX_READING_AGE */
    private static boolean recent(String measuredAt) {
        if (measuredAt == null || measuredAt.length() < 19) return false;
        try {
            Instant at = java.time.LocalDateTime.parse(measuredAt.substring(0, 19).replace(' ', 'T'))
                    .atZone(ZoneId.of("Europe/Warsaw")).toInstant();
            return at.isAfter(Instant.now().minus(MAX_READING_AGE));
        } catch (java.time.format.DateTimeParseException e) {
            return false;
        }
    }

    private JsonNode imgwStations() {
        Cached<JsonNode> cached = imgwStations;
        if (cached != null && cached.fresh()) return cached.value();
        try {
            JsonNode list = openData.get(URI.create("https://danepubliczne.imgw.pl/api/data/hydro/"));
            if (list.isArray()) {
                imgwStations = new Cached<>(list, System.currentTimeMillis());
                return list;
            }
        } catch (Exception e) {
            log.warn("IMGW request failed: {}", e.getMessage());
        }
        return cached == null ? null : cached.value();   // stale data beats none
    }

    private static double distanceKm(double lat1, double lon1, double lat2, double lon2) {
        double dLat = Math.toRadians(lat2 - lat1), dLon = Math.toRadians(lon2 - lon1);
        double a = Math.pow(Math.sin(dLat / 2), 2)
                + Math.cos(Math.toRadians(lat1)) * Math.cos(Math.toRadians(lat2)) * Math.pow(Math.sin(dLon / 2), 2);
        return 6371 * 2 * Math.atan2(Math.sqrt(a), Math.sqrt(1 - a));
    }
}

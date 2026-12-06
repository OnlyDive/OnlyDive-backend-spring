package com.onlydive.onlydive.service;

import com.fasterxml.jackson.databind.JsonNode;

import java.util.ArrayList;
import java.util.List;

/** distance from a point to a GeoJSON shape, good enough for a few hundred metres */
final class Geo {

    private Geo() {}

    /**
     * true when (lat, lng) is inside an area of the shape, within areaMetres of its edge,
     * or within lineMetres of one of its lines.
     */
    static boolean isNear(JsonNode geojson, double lat, double lng, double areaMetres, double lineMetres) {
        String type = geojson.path("type").asText("");
        double limit = type.endsWith("LineString") ? lineMetres : areaMetres;
        return distance(geojson, lat, lng) <= limit;
    }

    /**
     * metres from the point to the shape, 0 inside an area. A single point (how big bays and seas
     * are often mapped) cannot be measured and counts as 0.
     */
    static double distance(JsonNode geojson, double lat, double lng) {
        JsonNode c = geojson.path("coordinates");
        return switch (geojson.path("type").asText("")) {
            case "Point" -> 0;
            case "LineString" -> distance(List.of(c), lat, lng);
            case "MultiLineString" -> distance(list(c), lat, lng);
            case "Polygon" -> areaDistance(list(c), lat, lng);
            case "MultiPolygon" -> {
                double best = Double.MAX_VALUE;
                for (JsonNode polygon : c) best = Math.min(best, areaDistance(list(polygon), lat, lng));
                yield best;
            }
            default -> Double.MAX_VALUE;
        };
    }

    private static List<JsonNode> list(JsonNode array) {
        List<JsonNode> out = new ArrayList<>();
        array.forEach(out::add);
        return out;
    }

    /** the first ring is the outline, the others are islands */
    private static double areaDistance(List<JsonNode> rings, double lat, double lng) {
        if (rings.isEmpty()) return Double.MAX_VALUE;
        boolean inside = contains(rings.get(0), lat, lng);
        for (int i = 1; i < rings.size(); i++)
            if (contains(rings.get(i), lat, lng)) inside = false;
        return inside ? 0 : distance(rings, lat, lng);
    }

    /** ray casting */
    private static boolean contains(JsonNode ring, double lat, double lng) {
        boolean inside = false;
        for (int i = 0, j = ring.size() - 1; i < ring.size(); j = i++) {
            double xi = ring.get(i).get(0).asDouble(), yi = ring.get(i).get(1).asDouble();
            double xj = ring.get(j).get(0).asDouble(), yj = ring.get(j).get(1).asDouble();
            if ((yi > lat) != (yj > lat) && lng < (xj - xi) * (lat - yi) / (yj - yi) + xi) inside = !inside;
        }
        return inside;
    }

    /** shortest distance in metres from the point to any segment of the lines */
    private static double distance(List<JsonNode> lines, double lat, double lng) {
        double kx = 111_320 * Math.cos(Math.toRadians(lat)), ky = 110_540;
        double best = Double.MAX_VALUE;
        for (JsonNode line : lines) {
            for (int i = 1; i < line.size(); i++) {
                double ax = (line.get(i - 1).get(0).asDouble() - lng) * kx, ay = (line.get(i - 1).get(1).asDouble() - lat) * ky;
                double bx = (line.get(i).get(0).asDouble() - lng) * kx, by = (line.get(i).get(1).asDouble() - lat) * ky;
                double dx = bx - ax, dy = by - ay, len = dx * dx + dy * dy;
                double t = len == 0 ? 0 : Math.max(0, Math.min(1, -(ax * dx + ay * dy) / len));
                best = Math.min(best, Math.hypot(ax + t * dx, ay + t * dy));
            }
        }
        return best;
    }
}

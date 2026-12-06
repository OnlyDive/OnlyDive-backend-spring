package com.onlydive.onlydive.service;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.node.JsonNodeFactory;
import com.fasterxml.jackson.databind.node.MissingNode;
import com.fasterxml.jackson.databind.node.ObjectNode;
import com.onlydive.onlydive.dto.SpotLookupDto;
import com.onlydive.onlydive.model.SiteTypeEnum;
import com.onlydive.onlydive.model.WaterTypeEnum;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.web.util.UriComponentsBuilder;

import java.net.URI;
import java.util.*;
import java.util.concurrent.ConcurrentHashMap;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Suggests details for a point on the map from open data. Every step has a fallback, so one
 * service being down does not break the form:
 * - is it water: BDOT10k (GUGiK) in Poland, else OpenStreetMap (Nominatim, Overpass mirrors)
 * - name and kind: Nominatim, else Photon; without a name the kind comes from BDOT10k
 * - depth: Wikidata, else the infobox of the Polish Wikipedia article
 * - region: Nominatim
 */
@Service
@RequiredArgsConstructor
@Slf4j
public class SpotLookupService {

    /** how far from water a spot may be: the edge of a lake or the sea, the line of a river */
    private static final double NEAR_AREA_METRES = 150;
    private static final double NEAR_LINE_METRES = 300;
    /** farther than this from any named water the point is land, even when Overpass cannot be asked */
    private static final double SURELY_LAND_METRES = 1_000;
    /** how far from a bay's point the shore of its lake is looked for */
    private static final double LAKE_AROUND_BAY_METRES = 600;

    private final OpenDataClient openData;
    private final BdotWater bdotWater;
    /** results by point rounded to ~10 m; the open data barely changes */
    private final Map<String, SpotLookupDto> cache = new ConcurrentHashMap<>();

    public SpotLookupDto lookup(double lat, double lng) {
        String key = String.format(Locale.ROOT, "%.4f,%.4f", lat, lng);
        SpotLookupDto cached = cache.get(key);
        if (cached != null) return cached;

        List<String> sources = new ArrayList<>();
        String name = null;
        SiteTypeEnum siteType = null;
        WaterTypeEnum waterType = null;
        Double maxDepth = null;

        // 1. named water nearby (name, kind, Wikidata link): Nominatim, or Photon when Nominatim is down
        NamedWater named = nominatimWater(lat, lng);
        if (named == null) named = photonWater(lat, lng);

        // 2. is the point on or next to water: the official Polish topographic database first,
        //    then OpenStreetMap (named water from step 1, unnamed water from Overpass)
        BdotWater.Found bdot = BdotWater.covers(lat, lng) ? bdotWater.kindAt(lat, lng) : null;
        BdotWater.Kind official = bdot == null ? null : bdot.kind();
        // the official name: used when OpenStreetMap has no usable named water at the point
        String officialName = bdot == null ? null : bdot.name();
        JsonNode water = named != null && named.near() ? named.place() : null;
        Boolean onWater;
        if (water != null) {
            onWater = true;
        } else if (official != null) {
            onWater = official != BdotWater.Kind.NONE;
        } else if (named != null && named.distance() > SURELY_LAND_METRES && !BdotWater.covers(lat, lng)) {
            // more than 1 km from any named water: land, no need to wait for Overpass
            // (not in Poland: there a big lake's name may be far away, and BDOT10k just failed)
            onWater = false;
        } else {
            JsonNode unnamed = overpassWater(lat, lng);
            if (unnamed != null && !unnamed.isMissingNode()) {
                water = unnamed;
                onWater = true;
            } else if (unnamed != null) {
                onWater = false;
            } else {
                // nothing could be asked about unnamed water: far from any named water is surely land
                onWater = named != null && named.distance() > SURELY_LAND_METRES && !BdotWater.covers(lat, lng) ? false : null;
            }
        }
        if (official != null && official != BdotWater.Kind.NONE) sources.add("BDOT10k");

        // the point is next to a named river but BDOT10k sees standing water there (e.g. an unnamed
        // flooded quarry beside a stream): the spot is that pond, not the river, so the river's name
        // and kind would be wrong
        if (water != null && water == (named == null ? null : named.place()) && named.distance() > 0
                && official == BdotWater.Kind.STANDING
                && siteTypeOf(water.path("category").asText(), water.path("type").asText(), water.path("name").asText("")) == SiteTypeEnum.RIVER) {
            water = null;
        }

        // OpenStreetMap calls parts of lakes "bay" too (e.g. Przejma on Lake Ukiel in Olsztyn): when
        // BDOT10k sees inland water there it is not the sea, and the spot is on the whole lake
        boolean inland = official == BdotWater.Kind.STANDING || official == BdotWater.Kind.FLOWING;
        boolean bayOfLake = false;
        if (water != null && inland && typeOf(water) == SiteTypeEnum.SEA) {
            JsonNode lake = lakeAround(lat, lng);
            if (isNamedLake(lake)) water = lake;
            else bayOfLake = true;
        } else if (water == null && inland && named != null && named.place().path("type").asText("").equals("bay")) {
            // far from the bay's point, but still on its lake: take the lake's name
            JsonNode lake = lakeAround(lat, lng);
            if (isNamedLake(lake)) water = lake;
        }

        if (water != null) {
            sources.add(0, "OpenStreetMap");
            if (bayOfLake) {
                // the lake around the bay could not be asked: keep the bay's name as it is
                siteType = official == BdotWater.Kind.FLOWING ? SiteTypeEnum.RIVER : SiteTypeEnum.LAKE;
                name = officialName != null ? suggestedName(officialName, siteType) : water.path("name").asText(null);
            } else if (official == BdotWater.Kind.SEA) {
                // e.g. a harbour basin mapped in OpenStreetMap as plain water: it is still the sea
                siteType = SiteTypeEnum.SEA;
                name = water.path("name").asText(null);
            } else {
                siteType = typeOf(water);
                name = suggestedName(water.path("name").asText(null), siteType);
            }
            maxDepth = depthOf(water.path("extratags"), siteType, sources);
        } else if (official != null && official != BdotWater.Kind.NONE) {
            // water without a name in OpenStreetMap: the kind comes from BDOT10k
            siteType = switch (official) {
                case SEA -> SiteTypeEnum.SEA;
                case FLOWING -> SiteTypeEnum.RIVER;
                default -> SiteTypeEnum.LAKE;
            };
            name = suggestedName(officialName, siteType);
        }
        // a big lagoon, gulf or lake that OpenStreetMap does not return for the point itself
        // (e.g. the Vistula Lagoon, mapped as a huge outline): look for it by name nearby
        JsonNode big = null;
        if (name == null && official != null && official != BdotWater.Kind.NONE) {
            big = largeWaterAround(lat, lng, official == BdotWater.Kind.SEA ? SEA_SEARCHES : LAKE_SEARCHES);
            if (big != null) {
                SiteTypeEnum bigType = typeOf(big);
                // BDOT10k draws some lakes with rivers running through as flowing water (e.g. Drużno)
                if (official != BdotWater.Kind.FLOWING || bigType == SiteTypeEnum.LAKE
                        || bigType == SiteTypeEnum.RESERVOIR) {
                    if (official == BdotWater.Kind.FLOWING) siteType = bigType;
                    name = suggestedName(big.path("name").asText(null), siteType);
                }
            }
        }
        // the name came from BDOT10k, so OpenStreetMap's own entry for that lake was never read, and
        // with it the depth (OSM tag, Wikidata, Wikipedia): find the entry and check it is the same lake
        if (maxDepth == null && name != null && (siteType == SiteTypeEnum.LAKE || siteType == SiteTypeEnum.RESERVOIR)) {
            if (big == null) big = largeWaterAround(lat, lng, LAKE_SEARCHES);
            if (big != null && sameLake(name, big.path("name").asText(""))) {
                maxDepth = depthOf(big.path("extratags"), siteType, sources);
            }
        }
        if (siteType != null) waterType = siteType == SiteTypeEnum.SEA ? WaterTypeEnum.SALT : WaterTypeEnum.FRESH;

        String region = region(lat, lng);
        if (region != null && !sources.contains("OpenStreetMap")) sources.add("OpenStreetMap");

        SpotLookupDto result = new SpotLookupDto(onWater, name, siteType, waterType, maxDepth, region, sources);
        if (onWater != null) cache.put(key, result);
        return result;
    }

    /** the depth from OpenStreetMap's depth tag, else Wikidata, else the Polish Wikipedia article */
    private Double depthOf(JsonNode extra, SiteTypeEnum siteType, List<String> sources) {
        Double depth = parseDepth(extra.path("depth").asText(null));
        String wikidata = extra.path("wikidata").asText(null);
        if (depth == null && wikidata != null && siteType != SiteTypeEnum.SEA && siteType != SiteTypeEnum.RIVER) {
            JsonNode entity = wikidataEntity(wikidata);
            depth = wikidataDepth(entity);
            if (depth != null) sources.add("Wikidata");
            else {
                depth = wikipediaDepth(entity.path("sitelinks").path("plwiki").path("title").asText(null));
                if (depth != null) sources.add("Wikipedia");
            }
        }
        return depth;
    }

    /** "Jezioro Ukiel" and "Ukiel" are the same lake; a different name is another water body */
    private static boolean sameLake(String a, String b) {
        String x = a.toLowerCase(Locale.ROOT).replaceFirst("^(jezioro|zalew|zbiornik) ", "").trim();
        String y = b.toLowerCase(Locale.ROOT).replaceFirst("^(jezioro|zalew|zbiornik) ", "").trim();
        return !x.isEmpty() && !y.isEmpty() && (x.equals(y) || x.contains(y) || y.contains(x));
    }

    /** the closest named water, whether it is within reach of the point, and how far it is */
    private record NamedWater(JsonNode place, boolean near, double distance) {}

    private static boolean isWater(String category, String type) {
        return category.equals("water") || category.equals("waterway")
                || (category.equals("natural") && Set.of("water", "bay", "strait", "coastline").contains(type))
                || (category.equals("place") && type.equals("sea"));
    }

    /** null when Nominatim could not be asked */
    private NamedWater nominatimWater(double lat, double lng) {
        URI uri = UriComponentsBuilder.fromHttpUrl("https://nominatim.openstreetmap.org/reverse")
                .queryParam("format", "jsonv2")
                .queryParam("lat", lat)
                .queryParam("lon", lng)
                .queryParam("layer", "natural")
                .queryParam("zoom", 14)
                .queryParam("extratags", 1)
                .queryParam("polygon_geojson", 1)
                .queryParam("polygon_threshold", 0.0002)
                .queryParam("accept-language", "pl")
                .build().toUri();
        JsonNode place;
        try {
            place = openData.nominatim(uri);
        } catch (Exception e) {
            log.warn("Nominatim water lookup failed for {},{}: {}", lat, lng, e.getMessage());
            return null;
        }
        if (!isWater(place.path("category").asText(""), place.path("type").asText("")))
            return new NamedWater(place, false, Double.MAX_VALUE);
        boolean near = Geo.isNear(place.path("geojson"), lat, lng, NEAR_AREA_METRES, NEAR_LINE_METRES);
        double distance = Geo.distance(place.path("geojson"), lat, lng);
        // a bay mapped as a single point says nothing about how big it is: it counts only close to
        // that point (in Poland BDOT10k still knows whether there is water farther away)
        if (BdotWater.covers(lat, lng) && place.path("type").asText("").equals("bay")
                && place.path("geojson").path("type").asText("").equals("Point")) {
            double dy = (place.path("lat").asDouble() - lat) * 111_000;
            double dx = (place.path("lon").asDouble() - lng) * 111_000 * Math.cos(Math.toRadians(lat));
            distance = Math.hypot(dx, dy);
            near = distance <= NEAR_LINE_METRES;
        }
        return new NamedWater(place, near, distance);
    }

    /**
     * The smallest named water body whose outline's bounding box contains the point, found with
     * Nominatim searches (words such as "zalew" or tags such as "[water=lake]"). Nominatim's tag-free text search in a
     * box of about 30 km; null when none is found or it cannot be asked.
     */
    /** a Nominatim text or tag query and the half-width (in degrees) of the box it is asked in */
    private record WaterSearch(String query, double halfDegrees) {}

    // a small box first: in lake districts a wide one returns more water than Nominatim's 40 results
    private static final List<WaterSearch> LAKE_SEARCHES = List.of(
            new WaterSearch("[water=lake]", 0.06), new WaterSearch("[water=lake]", 0.25),
            new WaterSearch("[water=reservoir]", 0.06), new WaterSearch("[water=reservoir]", 0.25),
            new WaterSearch("[natural=water]", 0.06));
    private static final List<WaterSearch> SEA_SEARCHES = List.of(
            new WaterSearch("zalew", 0.5), new WaterSearch("zatoka", 0.5));

    private JsonNode largeWaterAround(double lat, double lng, List<WaterSearch> searches) {
        JsonNode best = null;
        double bestArea = Double.MAX_VALUE;
        for (WaterSearch search : searches) {
            if (best != null) break;
            double dLat = search.halfDegrees(), dLng = dLat / Math.cos(Math.toRadians(lat));
            String term = search.query();
            URI uri = UriComponentsBuilder.fromHttpUrl("https://nominatim.openstreetmap.org/search")
                    .queryParam("format", "jsonv2")
                    .queryParam("q", term)
                    .queryParam("viewbox", String.format(Locale.ROOT, "%.5f,%.5f,%.5f,%.5f",
                            lng - dLng, lat + dLat, lng + dLng, lat - dLat))
                    .queryParam("bounded", 1)
                    .queryParam("limit", 40)
                    .queryParam("extratags", 1)
                    .queryParam("accept-language", "pl")
                    .build().encode().toUri();
            try {
                for (JsonNode place : openData.nominatim(uri)) {
                    String category = place.path("category").asText(""), type = place.path("type").asText("");
                    if (!place.has("name") || !isWater(category, type)) continue;
                    JsonNode box = place.path("boundingBox").isMissingNode() ? place.path("boundingbox") : place.path("boundingBox");
                    if (box.size() != 4) continue;
                    double south = box.get(0).asDouble(), north = box.get(1).asDouble();
                    double west = box.get(2).asDouble(), east = box.get(3).asDouble();
                    if (lat < south || lat > north || lng < west || lng > east) continue;
                    double area = (north - south) * (east - west);
                    // a water body known to Wikidata beats a marina or bay with the same outline; then the smallest wins
                    if (place.path("extratags").has("wikidata")) area -= 1_000;
                    if (area < bestArea) {
                        bestArea = area;
                        best = place;
                    }
                }
            } catch (Exception e) {
                log.warn("Nominatim water search failed for {},{}: {}", lat, lng, e.getMessage());
                break;
            }
        }
        return best;
    }

    /**
     * The named lake or reservoir at the point: Nominatim's tag search in a box of a few hundred
     * metres, then Overpass. Null or a missing node when neither finds one.
     */
    private JsonNode lakeAround(double lat, double lng) {
        double dLat = LAKE_AROUND_BAY_METRES / 111_000, dLng = dLat / Math.cos(Math.toRadians(lat));
        for (String tag : new String[]{"[water=lake]", "[water=reservoir]"}) {
            URI uri = UriComponentsBuilder.fromHttpUrl("https://nominatim.openstreetmap.org/search")
                    .queryParam("format", "jsonv2")
                    .queryParam("q", tag)
                    .queryParam("viewbox", String.format(Locale.ROOT, "%.5f,%.5f,%.5f,%.5f",
                            lng - dLng, lat + dLat, lng + dLng, lat - dLat))
                    .queryParam("bounded", 1)
                    .queryParam("limit", 10)
                    .queryParam("extratags", 1)
                    .queryParam("accept-language", "pl")
                    .build().encode().toUri();
            try {
                JsonNode best = null;
                for (JsonNode place : openData.nominatim(uri)) {
                    if (place.path("name").asText("").isBlank()) continue;
                    // a lake known to Wikidata says more than a nameless-looking pond
                    if (best == null || (!best.path("extratags").has("wikidata") && place.path("extratags").has("wikidata")))
                        best = place;
                }
                if (best != null) return best;
            } catch (Exception e) {
                log.warn("Nominatim lake search failed for {},{}: {}", lat, lng, e.getMessage());
                break;
            }
        }
        return overpassWater(lat, lng, LAKE_AROUND_BAY_METRES);
    }

    /**
     * Photon (komoot) has the same OpenStreetMap data on other servers. It gives no outlines,
     * so its water counts as "near" only within a few hundred metres of the feature's point.
     */
    private NamedWater photonWater(double lat, double lng) {
        URI uri = UriComponentsBuilder.fromHttpUrl("https://photon.komoot.io/reverse")
                .queryParam("lat", lat)
                .queryParam("lon", lng)
                .queryParam("limit", 8)
                .queryParam("radius", 2)
                .queryParam("lang", "default")
                .build().toUri();
        try {
            for (JsonNode f : openData.get(uri).path("features")) {
                JsonNode p = f.path("properties");
                String category = p.path("osm_key").asText(""), type = p.path("osm_value").asText("");
                if (!isWater(category, type) || !p.has("name")) continue;
                ObjectNode place = JsonNodeFactory.instance.objectNode();
                place.put("category", category).put("type", type).put("name", p.path("name").asText());
                place.set("extratags", JsonNodeFactory.instance.objectNode());
                JsonNode c = f.path("geometry").path("coordinates");
                ObjectNode point = JsonNodeFactory.instance.objectNode().put("type", "LineString");
                point.set("coordinates", JsonNodeFactory.instance.arrayNode().add(c).add(c));
                double distance = Geo.distance(point, lat, lng);
                // the point of a big lake can be far from its shore, so "near" is generous here
                return new NamedWater(place, distance <= NEAR_LINE_METRES * 3, distance);
            }
            return new NamedWater(MissingNode.getInstance(), false, Double.MAX_VALUE);
        } catch (Exception e) {
            log.warn("Photon water lookup failed for {},{}: {}", lat, lng, e.getMessage());
            return null;
        }
    }

    /**
     * Any water within reach of the point, shaped like a Nominatim result; a missing node when
     * there is none, null when no Overpass server could be reached.
     */
    private JsonNode overpassWater(double lat, double lng) {
        return overpassWater(lat, lng, NEAR_AREA_METRES);
    }

    /** as above, looking for lakes whose shore is within areaMetres; named water with Wikidata wins */
    private JsonNode overpassWater(double lat, double lng, double areaMetres) {
        String p = String.format(Locale.ROOT, "%.6f,%.6f", lat, lng);
        String query = "[out:json][timeout:10];("
                + String.format(Locale.ROOT, "way(around:%d,%s)[natural=water];relation(around:%d,%s)[natural=water];",
                        (int) areaMetres, p, (int) areaMetres, p)
                + String.format(Locale.ROOT, "way(around:%d,%s)[waterway~\"^(river|canal)$\"];", (int) NEAR_LINE_METRES, p)
                + ");out tags;";
        try {
            JsonNode best = null;
            for (JsonNode e : openData.overpass(query).path("elements"))
                if (best == null || rank(e) > rank(best)) best = e;
            if (best == null) return MissingNode.getInstance();
            JsonNode tags = best.path("tags");
            ObjectNode place = JsonNodeFactory.instance.objectNode();
            if (tags.has("waterway")) {
                place.put("category", "waterway").put("type", tags.path("waterway").asText());
            } else if (tags.has("place") || "bay".equals(tags.path("natural").asText())) {
                place.put("category", "natural").put("type", "bay");
            } else {
                place.put("category", "water").put("type", tags.path("water").asText("lake"));
            }
            if (tags.has("name")) place.put("name", tags.path("name").asText());
            place.set("extratags", tags);
            return place;
        } catch (Exception e) {
            log.warn("Overpass water lookup failed for {}: {}", p, e.getMessage());
            return null;
        }
    }

    /** a named water body known to Wikidata says more than a nameless pond or a ditch */
    private static int rank(JsonNode element) {
        JsonNode tags = element.path("tags");
        return (tags.has("name") ? 2 : 0) + (tags.has("wikidata") ? 1 : 0);
    }

    private boolean isNamedLake(JsonNode water) {
        return water != null && !water.isMissingNode() && water.has("name") && typeOf(water) != SiteTypeEnum.SEA;
    }

    private SiteTypeEnum typeOf(JsonNode water) {
        return siteTypeOf(water.path("category").asText(), water.path("type").asText(), water.path("name").asText(""));
    }

    private SiteTypeEnum siteTypeOf(String category, String type, String name) {
        String lower = name.toLowerCase(Locale.ROOT);
        if (category.equals("place") || Set.of("bay", "strait", "coastline").contains(type)
                || lower.startsWith("zatoka") || lower.contains("morze"))
            return SiteTypeEnum.SEA;
        if (category.equals("waterway") || Set.of("river", "canal", "stream").contains(type))
            return SiteTypeEnum.RIVER;
        if (type.equals("quarry_lake") || lower.contains("kamienioł") || lower.contains("kamieniol"))
            return SiteTypeEnum.QUARRY;
        if (Set.of("reservoir", "basin").contains(type) || lower.startsWith("zalew") || lower.startsWith("zbiornik"))
            return SiteTypeEnum.RESERVOIR;
        return SiteTypeEnum.LAKE;
    }

    /** "Hańcza" -> "Jezioro Hańcza" */
    private String suggestedName(String name, SiteTypeEnum type) {
        if (name == null || name.isBlank()) return null;
        name = name.split(" - ")[0].trim();
        String lower = name.toLowerCase(Locale.ROOT);
        boolean hasPrefix = lower.startsWith("jezioro") || lower.startsWith("zalew") || lower.startsWith("staw")
                || lower.startsWith("zbiornik") || lower.startsWith("kamienioł") || lower.startsWith("zatoka");
        if (type == SiteTypeEnum.LAKE && !hasPrefix) return "Jezioro " + name;
        return name;
    }

    private Double parseDepth(String depth) {
        if (depth == null) return null;
        try {
            return Double.parseDouble(depth.replace(",", ".").replaceAll("[^0-9.]", ""));
        } catch (NumberFormatException e) {
            return null;
        }
    }

    private JsonNode wikidataEntity(String id) {
        if (!id.matches("Q\\d+")) return MissingNode.getInstance();
        try {
            return openData.get(URI.create("https://www.wikidata.org/wiki/Special:EntityData/" + id + ".json"))
                    .path("entities").path(id);
        } catch (Exception e) {
            log.warn("Wikidata lookup failed for {}: {}", id, e.getMessage());
            return MissingNode.getInstance();
        }
    }

    /** P4511 "vertical depth" in metres, e.g. Hańcza (Q1423135) = 108.5 */
    private Double wikidataDepth(JsonNode entity) {
        for (JsonNode claim : entity.path("claims").path("P4511")) {
            JsonNode value = claim.path("mainsnak").path("datavalue").path("value");
            if (value.path("unit").asText("").endsWith("/Q11573"))   // metre
                return Math.abs(value.path("amount").asDouble());
        }
        return null;
    }

    private static final Pattern INFOBOX_DEPTH =
            Pattern.compile("\\|\\s*głębokość (?:max|maksymalna)\\s*=\\s*([^\\n|]+)");
    private static final Pattern NUMBER = Pattern.compile("\\d+(?:[.,]\\d+)?");

    /** "|głębokość max = 73-74,2" in the infobox of the Polish Wikipedia article -> 74.2 */
    private Double wikipediaDepth(String title) {
        if (title == null) return null;
        URI uri = UriComponentsBuilder.fromHttpUrl("https://pl.wikipedia.org/w/api.php")
                .queryParam("action", "parse")
                .queryParam("page", title)
                .queryParam("prop", "wikitext")
                .queryParam("section", 0)
                .queryParam("redirects", 1)
                .queryParam("format", "json")
                .encode().build().toUri();
        try {
            String wikitext = openData.get(uri).path("parse").path("wikitext").path("*").asText("");
            Matcher field = INFOBOX_DEPTH.matcher(wikitext);
            if (!field.find()) return null;
            Double deepest = null;
            Matcher number = NUMBER.matcher(field.group(1));
            while (number.find()) {
                double value = Double.parseDouble(number.group().replace(',', '.'));
                if (deepest == null || value > deepest) deepest = value;
            }
            return deepest;
        } catch (Exception e) {
            log.warn("Wikipedia depth lookup failed for {}: {}", title, e.getMessage());
            return null;
        }
    }

    /** "gmina Krasnopol, powiat sejneński, województwo podlaskie" */
    private String region(double lat, double lng) {
        URI uri = UriComponentsBuilder.fromHttpUrl("https://nominatim.openstreetmap.org/reverse")
                .queryParam("format", "jsonv2")
                .queryParam("lat", lat)
                .queryParam("lon", lng)
                .queryParam("zoom", 10)
                .queryParam("accept-language", "pl")
                .build().toUri();
        try {
            JsonNode address = openData.nominatim(uri).path("address");
            List<String> parts = new ArrayList<>();
            for (String field : List.of("municipality", "county", "state")) {
                String value = address.path(field).asText(null);
                if (value != null && !value.isBlank()) parts.add(value);
            }
            return parts.isEmpty() ? address.path("country").asText(null) : String.join(", ", parts);
        } catch (Exception e) {
            log.warn("Nominatim region lookup failed for {},{}: {}", lat, lng, e.getMessage());
            return null;
        }
    }
}

package com.onlydive.onlydive.service;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.springframework.http.MediaType;
import org.springframework.http.client.SimpleClientHttpRequestFactory;
import org.springframework.stereotype.Component;
import org.springframework.util.LinkedMultiValueMap;
import org.springframework.web.client.RestClient;

import java.io.IOException;
import java.net.URI;
import java.nio.charset.StandardCharsets;
import java.util.List;

/** small HTTP helper for the free open-data APIs (OpenStreetMap Nominatim, Wikidata, IMGW, Open-Meteo) */
@Component
public class OpenDataClient {

    /** the public APIs ask clients to identify themselves; this names the app only */
    static final String USER_AGENT = "OnlyDive/0.1 (dive spot map; open-source student project)";

    /** public Overpass servers, tried in turn: the main one is often overloaded */
    private static final List<String> OVERPASS_SERVERS = List.of(
            "https://maps.mail.ru/osm/tools/overpass/api/interpreter",
            "https://overpass-api.de/api/interpreter",
            "https://overpass.openstreetmap.fr/api/interpreter",
            "https://overpass.kumi.systems/api/interpreter",
            "https://overpass.private.coffee/api/interpreter");

    private final RestClient restClient;
    private final RestClient overpassClient;
    private final ObjectMapper objectMapper;
    private long lastNominatimCall = 0;

    public OpenDataClient(ObjectMapper objectMapper) {
        SimpleClientHttpRequestFactory factory = new SimpleClientHttpRequestFactory();
        factory.setConnectTimeout(5_000);
        factory.setReadTimeout(20_000);
        this.restClient = RestClient.builder()
                .requestFactory(factory)
                .defaultHeader("User-Agent", USER_AGENT)
                .build();
        SimpleClientHttpRequestFactory quick = new SimpleClientHttpRequestFactory();
        quick.setConnectTimeout(4_000);
        quick.setReadTimeout(8_000);
        this.overpassClient = RestClient.builder()
                .requestFactory(quick)
                .defaultHeader("User-Agent", USER_AGENT)
                .build();
        this.objectMapper = objectMapper;
    }

    /** runs an Overpass QL query; a server that fails or answers with an error page is skipped */
    public JsonNode overpass(String query) throws IOException {
        LinkedMultiValueMap<String, String> form = new LinkedMultiValueMap<>();
        form.add("data", query);
        IOException last = new IOException("no Overpass server");
        // the form waits for this, so the mirrors together get at most ~12 s
        long deadline = System.currentTimeMillis() + 12_000;
        for (String server : OVERPASS_SERVERS) {
            if (System.currentTimeMillis() > deadline) break;
            try {
                byte[] body = overpassClient.post().uri(server)
                        .contentType(MediaType.APPLICATION_FORM_URLENCODED)
                        .body(form)
                        .retrieve().body(byte[].class);
                JsonNode json = objectMapper.readTree(new String(body == null ? new byte[0] : body, StandardCharsets.UTF_8));
                if (json.has("elements")) return json;
            } catch (Exception e) {
                last = new IOException(server + ": " + String.valueOf(e.getMessage()).lines().findFirst().orElse(""), e);
            }
        }
        throw last;
    }

    /** the body as text (for services that answer in XML) */
    public String text(URI uri) {
        byte[] body = restClient.get().uri(uri).retrieve().body(byte[].class);
        return new String(body == null ? new byte[0] : body, StandardCharsets.UTF_8);
    }

    public JsonNode get(URI uri) throws IOException {
        byte[] body = restClient.get().uri(uri).accept(MediaType.APPLICATION_JSON).retrieve().body(byte[].class);
        return objectMapper.readTree(new String(body == null ? new byte[0] : body, StandardCharsets.UTF_8));
    }

    /** Nominatim allows at most one request per second */
    public synchronized JsonNode nominatim(URI uri) throws IOException {
        long wait = 1_100 - (System.currentTimeMillis() - lastNominatimCall);
        if (wait > 0) {
            try {
                Thread.sleep(wait);
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
            }
        }
        lastNominatimCall = System.currentTimeMillis();
        return get(uri);
    }
}

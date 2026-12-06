package com.onlydive.onlydive.service;

import lombok.extern.slf4j.Slf4j;
import org.springframework.core.io.ClassPathResource;
import org.springframework.http.client.JdkClientHttpRequestFactory;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;

import javax.net.ssl.SSLContext;
import javax.net.ssl.TrustManager;
import javax.net.ssl.TrustManagerFactory;
import javax.net.ssl.X509TrustManager;
import java.io.InputStream;
import java.net.URI;
import java.net.http.HttpClient;
import java.nio.charset.StandardCharsets;
import java.security.KeyStore;
import java.security.cert.CertificateFactory;
import java.security.cert.X509Certificate;
import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.concurrent.CompletableFuture;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Surface water from BDOT10k, the official topographic database of Poland (GUGiK), through its
 * public WMS. It has every lake, pond and river, also those without a name.
 */
@Component
@Slf4j
class BdotWater {

    enum Kind { STANDING, FLOWING, SEA, NONE }

    /** what BDOT10k has at a point; the name is null for water without one */
    record Found(Kind kind, String name) {
        static final Found NONE = new Found(Kind.NONE, null);
    }

    private static final String WMS =
            "https://mapy.geoportal.gov.pl/wss/service/pub/guest/kompozycja_BDOT10k_WMS/MapServer/WMSServer";
    /** the map asked for is 1 km wide at 101 px (~10 m a pixel; the water layers are not drawn when zoomed out further) */
    private static final double HALF_METRES = 500;
    private static final int SIZE = 101;
    /** points around the click that are checked too, so a spot on the shore counts: ~120 m away */
    private static final int RING_PX = 12;

    private final RestClient client;

    BdotWater() throws Exception {
        HttpClient http = HttpClient.newBuilder()
                .sslContext(sslContextWithCertum())
                .connectTimeout(Duration.ofSeconds(5))
                .build();
        JdkClientHttpRequestFactory factory = new JdkClientHttpRequestFactory(http);
        // big water polygons make the server slow at times; one retry follows a timeout
        factory.setReadTimeout(Duration.ofSeconds(12));
        this.client = RestClient.builder()
                .requestFactory(factory)
                .defaultHeader("User-Agent", OpenDataClient.USER_AGENT)
                .build();
    }

    /**
     * geoportal.gov.pl is signed by "Certum Trusted Root CA", which some JDKs (e.g. OpenJDK 22)
     * do not ship. This client trusts the JDK's own roots plus that one root (exported from
     * the cacerts of Corretto 17, see resources/certs); nothing else in the app changes.
     */
    private static SSLContext sslContextWithCertum() throws Exception {
        KeyStore trusted = KeyStore.getInstance(KeyStore.getDefaultType());
        trusted.load(null, null);
        TrustManagerFactory jdk = TrustManagerFactory.getInstance(TrustManagerFactory.getDefaultAlgorithm());
        jdk.init((KeyStore) null);
        int n = 0;
        for (TrustManager tm : jdk.getTrustManagers())
            if (tm instanceof X509TrustManager x509)
                for (X509Certificate root : x509.getAcceptedIssuers()) trusted.setCertificateEntry("jdk-" + n++, root);
        try (InputStream pem = new ClassPathResource("certs/certum-trusted-root-ca.pem").getInputStream()) {
            trusted.setCertificateEntry("certum-trusted-root-ca",
                    CertificateFactory.getInstance("X.509").generateCertificate(pem));
        }
        TrustManagerFactory tmf = TrustManagerFactory.getInstance(TrustManagerFactory.getDefaultAlgorithm());
        tmf.init(trusted);
        SSLContext context = SSLContext.getInstance("TLS");
        context.init(null, tmf.getTrustManagers(), null);
        return context;
    }

    /** a rough box around Poland; elsewhere BDOT10k has nothing */
    static boolean covers(double lat, double lng) {
        return lat >= 48.9 && lat <= 55.1 && lng >= 14.0 && lng <= 24.2;
    }

    /** the water at or next to the point; null when the service cannot be reached */
    Found kindAt(double lat, double lng) {
        double dLat = HALF_METRES / 110_540, dLng = HALF_METRES / (111_320 * Math.cos(Math.toRadians(lat)));
        // WMS 1.3.0 with EPSG:4326 takes the box as lat,lng
        String base = String.format(Locale.ROOT,
                "%s?service=WMS&version=1.3.0&request=GetFeatureInfo&layers=WPow,rz&query_layers=WPow,rz&styles="
                        + "&crs=EPSG:4326&bbox=%.6f,%.6f,%.6f,%.6f&width=%d&height=%d&info_format=text/xml&feature_count=3",
                WMS, lat - dLat, lng - dLng, lat + dLat, lng + dLng, SIZE, SIZE);
        int c = SIZE / 2;
        try {
            Found here = query(base, c, c);
            if (here.kind() != Kind.NONE) return here;
            List<CompletableFuture<Found>> ring = new ArrayList<>();
            for (int k = 0; k < 8; k++) {
                double a = Math.PI / 4 * k;
                int i = c + (int) Math.round(RING_PX * Math.cos(a)), j = c + (int) Math.round(RING_PX * Math.sin(a));
                ring.add(CompletableFuture.supplyAsync(() -> query(base, i, j)));
            }
            for (CompletableFuture<Found> f : ring) {
                Found found = f.join();
                if (found.kind() != Kind.NONE) return found;
            }
            return Found.NONE;
        } catch (Exception e) {
            log.warn("BDOT10k water lookup failed for {},{}: {}", lat, lng, e.getMessage());
            return null;
        }
    }

    private Found query(String base, int i, int j) {
        byte[] body;
        try {
            body = client.get().uri(URI.create(base + "&i=" + i + "&j=" + j)).retrieve().body(byte[].class);
        } catch (RuntimeException first) {
            body = client.get().uri(URI.create(base + "&i=" + i + "&j=" + j)).retrieve().body(byte[].class);
        }
        String xml = new String(body == null ? new byte[0] : body, StandardCharsets.UTF_8);
        if (!xml.contains("FeatureInfoResponse")) throw new IllegalStateException("unexpected answer from BDOT10k WMS");
        if (!xml.contains("<FIELDS")) return Found.NONE;
        String lower = xml.toLowerCase(Locale.ROOT);
        // a lake has its name in NAZWA_ZBIORNIKA, a river in NAZWA_CIEKU ("Null" when it has none)
        String name = attribute(xml, "NAZWA_ZBIORNIKA");
        if (name == null) name = attribute(xml, "NAZWA_CIEKU");
        if (lower.contains("x_kod=\"ptwp01\"") || lower.contains("morsk")) return new Found(Kind.SEA, name);
        if (lower.contains("płynąc") || lower.contains("x_kod=\"swrs")) return new Found(Kind.FLOWING, name);
        return new Found(Kind.STANDING, name);
    }

    private static String attribute(String xml, String name) {
        Matcher m = Pattern.compile(name + "=\"([^\"]*)\"").matcher(xml);
        while (m.find()) {
            String value = m.group(1).replace("&quot;", "\"").replace("&amp;", "&").trim();
            if (!value.isEmpty() && !value.equalsIgnoreCase("null")) return value;
        }
        return null;
    }
}

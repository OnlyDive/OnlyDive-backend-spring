package com.onlydive.onlydive.config.jackson;

import com.fasterxml.jackson.datatype.jsr310.JavaTimeModule;
import com.fasterxml.jackson.datatype.jsr310.deser.InstantDeserializer;
import com.fasterxml.jackson.datatype.jsr310.ser.InstantSerializer;
import org.jetbrains.annotations.NotNull;

import java.time.Instant;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.time.format.DateTimeFormatterBuilder;
import java.util.Locale;

public class TimeModule {

    private static final DateTimeFormatter FORMATTER = new DateTimeFormatterBuilder()
            .appendPattern("yyyy-MM-dd HH:mm:ss")
            .toFormatter(Locale.ENGLISH)
            // an Instant has no time zone; without one the formatter throws on every Instant
            .withZone(ZoneId.systemDefault());

    private static class GlobalInstantSerializer extends InstantSerializer {
        public GlobalInstantSerializer() {
            super(InstantSerializer.INSTANCE, false, false, FORMATTER);
        }
    }

    private static class GlobalInstantDeserializer extends InstantDeserializer<Instant> {
        public GlobalInstantDeserializer() {
            super(InstantDeserializer.INSTANT, FORMATTER);
        }
    }

    @NotNull
    public static JavaTimeModule javaTimeModule() {
        JavaTimeModule module = new JavaTimeModule();
        module.addSerializer(Instant.class, new GlobalInstantSerializer());
        module.addDeserializer(Instant.class, new GlobalInstantDeserializer());
        return module;
    }
}

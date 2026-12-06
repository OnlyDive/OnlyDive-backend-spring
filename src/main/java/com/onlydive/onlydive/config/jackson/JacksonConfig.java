package com.onlydive.onlydive.config.jackson;

import org.springframework.boot.autoconfigure.jackson.Jackson2ObjectMapperBuilderCustomizer;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;


@Configuration
public class JacksonConfig {

    /** adds the Instant format to Spring Boot's ObjectMapper instead of replacing it,
     * so Boot defaults stay (e.g. unknown JSON fields are ignored, dates are not timestamps) */
    @Bean
    public Jackson2ObjectMapperBuilderCustomizer instantFormatCustomizer() {
        return builder -> builder.modulesToInstall(TimeModule.javaTimeModule());
    }
}

package tn.esprit.autoloc.trajets.config;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

import java.time.Clock;

@Configuration
public class ClockConfig {
    /** Horloge injectable : permet de tester les règles qui dépendent de l'heure. */
    @Bean
    public Clock clock() {
        return Clock.systemDefaultZone();
    }
}

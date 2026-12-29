package tn.esprit.autoloc.gateway.config;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.HttpMethod;
import org.springframework.security.config.annotation.web.reactive.EnableWebFluxSecurity;
import org.springframework.security.config.web.server.ServerHttpSecurity;
import org.springframework.security.core.GrantedAuthority;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationConverter;
import org.springframework.security.oauth2.server.resource.authentication.ReactiveJwtAuthenticationConverterAdapter;
import org.springframework.security.web.server.SecurityWebFilterChain;
import org.springframework.security.web.server.context.NoOpServerSecurityContextRepository;

import java.util.Collection;
import java.util.List;
import java.util.Map;

@Configuration
@EnableWebFluxSecurity
public class SecurityConfig {

    @Bean
    public SecurityWebFilterChain securityFilterChain(
            ServerHttpSecurity http) {

        return http
                .csrf(ServerHttpSecurity.CsrfSpec::disable)
                .httpBasic(ServerHttpSecurity.HttpBasicSpec::disable)
                .formLogin(ServerHttpSecurity.FormLoginSpec::disable)

                .securityContextRepository(
                        NoOpServerSecurityContextRepository.getInstance()
                )

                .authorizeExchange(auth -> auth

                        // ==================== HEALTHCHECK ====================

                        .pathMatchers("/actuator/health")
                        .permitAll()

                                // ==================== DOCUMENTATION SWAGGER ====================

                                .pathMatchers(
                                        "/swagger-ui.html",
                                        "/swagger-ui/**",
                                        "/webjars/**",
                                        "/v3/api-docs/**",
                                        "/*/v3/api-docs/**")
                                .permitAll()

                                // Recherche de trajets (consultation publique)
                                .pathMatchers(HttpMethod.GET, "/reservation/search/rides/**")
                                .permitAll()

                        // ==================== TRAJETS ====================

                        // Démonstration du load balancing
                        .pathMatchers(HttpMethod.GET, "/trajets/instance")
                        .hasAnyRole("ADMIN", "CONDUCTEUR")

                        // Consultation générale des trajets
                        .pathMatchers(HttpMethod.GET, "/trajets/api/rides")
                        .hasAnyRole("ADMIN", "CONDUCTEUR", "PASSAGER")

                        // Consultation des trajets du conducteur
                        .pathMatchers(HttpMethod.GET,
                                "/trajets/api/rides/driver/*")
                        .hasAnyRole("ADMIN", "CONDUCTEUR")

                        // Publication d'un trajet
                        .pathMatchers(HttpMethod.POST, "/trajets/api/rides")
                        .hasRole("CONDUCTEUR")

                        // Modification et suppression
                        .pathMatchers(HttpMethod.PUT, "/trajets/api/rides/*")
                        .hasRole("CONDUCTEUR")

                        .pathMatchers(HttpMethod.DELETE, "/trajets/api/rides/*")
                        .hasRole("CONDUCTEUR")

                        // Gestion du cycle de vie
                        .pathMatchers(HttpMethod.POST,
                                "/trajets/api/rides/*/cancel",
                                "/trajets/api/rides/*/start",
                                "/trajets/api/rides/*/complete")
                        .hasRole("CONDUCTEUR")

                        // ==================== VEHICULES ====================

                        .pathMatchers(HttpMethod.GET,
                                "/trajets/api/rides/vehicles/**")
                        .hasAnyRole("ADMIN", "CONDUCTEUR")

                        .pathMatchers(HttpMethod.POST,
                                "/trajets/api/rides/vehicles")
                        .hasRole("CONDUCTEUR")

                        .pathMatchers(HttpMethod.PUT,
                                "/trajets/api/rides/vehicles/*")
                        .hasRole("CONDUCTEUR")

                        .pathMatchers(HttpMethod.DELETE,
                                "/trajets/api/rides/vehicles/*")
                        .hasRole("CONDUCTEUR")

                        // ==================== RESERVATION ====================

                        .pathMatchers(HttpMethod.GET,
                                "/reservation/bookings/passenger/*",
                                "/reservation/bookings/*/history",
                                "/reservation/bookings/*/waitlist-position")
                        .hasRole("PASSAGER")

                        .pathMatchers(HttpMethod.POST,
                                "/reservation/bookings",
                                "/reservation/bookings/waitlist",
                                "/reservation/bookings/*/confirm",
                                "/reservation/bookings/*/cancel",
                                "/reservation/bookings/*/reconfirm")
                        .hasRole("PASSAGER")

                        // ==================== PAIEMENT / WALLET ====================

                        .pathMatchers(HttpMethod.GET,
                                "/paiement/wallets/me",
                                "/paiement/transactions")
                        .hasRole("PASSAGER")

                        .pathMatchers(HttpMethod.POST,
                                "/paiement/wallets",
                                "/paiement/wallets/me/deposit")
                        .hasRole("PASSAGER")

                                // ==================== AVIS ====================

// Consultation des avis et scores de confiance
                                .pathMatchers(HttpMethod.GET,
                                        "/avis/review-rights/reviewer/*",
                                        "/avis/reviews/reviewer/*",
                                        "/avis/reviews/reviewee/*",
                                        "/avis/users/*/trust-score",
                                        "/avis/rides/search",
                                        "/avis/rides/*/reliability")
                                .hasAnyRole("CONDUCTEUR", "PASSAGER", "ADMIN")

// Tableau de bord conducteur
                                .pathMatchers(HttpMethod.GET,
                                        "/avis/drivers/*/dashboard")
                                .hasAnyRole("CONDUCTEUR", "ADMIN")

// Administration du microservice Avis
                                .pathMatchers("/avis/**")
                                .hasRole("ADMIN")

                        // ==================== NOTIFICATION ====================

                        .pathMatchers(HttpMethod.GET,
                                "/notification/api/notifications/user/*")
                        .hasAnyRole("CONDUCTEUR", "PASSAGER")

                        .pathMatchers(HttpMethod.PATCH,
                                "/notification/api/notifications/*/read")
                        .hasAnyRole("CONDUCTEUR", "PASSAGER")


                                // ==================== INCIDENTS ====================

// Déclenchement SOS et signalement
                                .pathMatchers(HttpMethod.POST,
                                        "/incidents/sos",
                                        "/incidents/incidents/report")
                                .hasRole("PASSAGER")

// Consultation et analyse des incidents
                                .pathMatchers(HttpMethod.GET,
                                        "/incidents/incidents",
                                        "/incidents/incidents/*/priority")
                                .hasRole("ADMIN")

// Administration du microservice Incidents
                                .pathMatchers("/incidents/**")
                                .hasRole("ADMIN")


                                // ==================== FIDELITE ====================

// Consultation du compte fidélité
                                .pathMatchers(HttpMethod.GET,
                                        "/fidelite/api/loyalty/accounts/user/*",
                                        "/fidelite/api/loyalty/accounts/user/*/history",
                                        "/fidelite/api/loyalty/accounts/user/*/badges",
                                        "/fidelite/api/loyalty/participants/user/*")
                                .hasRole("PASSAGER")

// Consultation des récompenses et badges
                                .pathMatchers(HttpMethod.GET,
                                        "/fidelite/api/loyalty/rewards",
                                        "/fidelite/api/loyalty/badges")
                                .hasAnyRole("PASSAGER", "ADMIN")

// Création du compte fidélité
                                .pathMatchers(HttpMethod.POST,
                                        "/fidelite/api/loyalty/accounts")
                                .hasRole("PASSAGER")

// Échange des points contre du crédit
                                .pathMatchers(HttpMethod.POST,
                                        "/fidelite/api/loyalty/accounts/redeem")
                                .hasRole("PASSAGER")

// Administration du microservice Fidélité
                                .pathMatchers("/fidelite/**")
                                .hasRole("ADMIN")

// Consultation des détails d'un trajet
                                .pathMatchers(HttpMethod.GET,
                                        "/trajets/api/rides/*")
                                .hasAnyRole("ADMIN", "CONDUCTEUR", "PASSAGER")

                                // ==================== SECURITE PAR DEFAUT ====================

                        .anyExchange().denyAll()
                )


                .oauth2ResourceServer(oauth2 -> oauth2
                        .jwt(jwt -> jwt.jwtAuthenticationConverter(
                                jwtAuthenticationConverter()
                        ))
                )

                .build();
    }

    private ReactiveJwtAuthenticationConverterAdapter
    jwtAuthenticationConverter() {

        JwtAuthenticationConverter converter =
                new JwtAuthenticationConverter();

        converter.setJwtGrantedAuthoritiesConverter(jwt -> {

            Map<String, Object> realmAccess =
                    jwt.getClaimAsMap("realm_access");

            if (realmAccess == null ||
                    !(realmAccess.get("roles") instanceof Collection<?> roles)) {
                return List.of();
            }

            return roles.stream()
                    .filter(String.class::isInstance)
                    .map(String.class::cast)
                    .map(role -> (GrantedAuthority)
                            new SimpleGrantedAuthority("ROLE_" + role))
                    .toList();
        });

        return new ReactiveJwtAuthenticationConverterAdapter(converter);
    }
}
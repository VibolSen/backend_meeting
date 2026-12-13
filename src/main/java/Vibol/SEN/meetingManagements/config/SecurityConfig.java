package Vibol.SEN.meetingManagements.config;

import Vibol.SEN.meetingManagements.security.JwtAuthenticationFilter;
import jakarta.servlet.http.HttpServletResponse;
import lombok.RequiredArgsConstructor;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.HttpMethod;
import org.springframework.security.authentication.AuthenticationManager;
import org.springframework.security.config.annotation.authentication.configuration.AuthenticationConfiguration;
import org.springframework.security.config.annotation.method.configuration.EnableMethodSecurity;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.annotation.web.configuration.EnableWebSecurity;
import org.springframework.security.config.http.SessionCreationPolicy;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.security.web.authentication.UsernamePasswordAuthenticationFilter;
import org.springframework.web.cors.CorsConfiguration;
import org.springframework.web.cors.CorsConfigurationSource;
import org.springframework.web.cors.UrlBasedCorsConfigurationSource;

import java.util.Arrays;
import java.util.List;

@Configuration
@EnableWebSecurity
@EnableMethodSecurity
@RequiredArgsConstructor
public class SecurityConfig {

    private final JwtAuthenticationFilter jwtAuthenticationFilter;

    @Value("${app.cors.allowed-origins:http://localhost:3000,http://127.0.0.1:3000}")
    private String allowedOriginsConfig;

    @Bean
    public PasswordEncoder passwordEncoder() {
        return new BCryptPasswordEncoder();
    }

    @Bean
    public AuthenticationManager authenticationManager(AuthenticationConfiguration configuration) throws Exception {
        return configuration.getAuthenticationManager();
    }

    @Bean
    public SecurityFilterChain securityFilterChain(HttpSecurity http) throws Exception {
        http
                .csrf(csrf -> csrf.disable())
                .cors(cors -> cors.configurationSource(corsConfigurationSource()))
                .sessionManagement(session -> session.sessionCreationPolicy(SessionCreationPolicy.STATELESS))
                .exceptionHandling(ex -> ex
                        .authenticationEntryPoint((request, response, authException) -> {
                            response.setContentType("application/json");
                            response.setStatus(HttpServletResponse.SC_UNAUTHORIZED);
                            response.getWriter().write("{\"error\": \"Unauthorized\", \"message\": \"" + authException.getMessage() + "\"}");
                        })
                        .accessDeniedHandler((request, response, accessDeniedException) -> {
                            response.setContentType("application/json");
                            response.setStatus(HttpServletResponse.SC_FORBIDDEN);
                            response.getWriter().write("{\"error\": \"Forbidden\", \"message\": \"Access denied: insufficient permissions\"}");
                        })
                )
                .authorizeHttpRequests(auth -> auth
                        // Public endpoints
                        .requestMatchers(HttpMethod.OPTIONS, "/**").permitAll()
                        .requestMatchers("/api/auth/login", "/api/auth/register", "/api/telegram/webhook", "/api/calendar-sync/feed/**", "/api/rooms/*/display-status", "/api/rooms/*/kiosk", "/api/rooms/*/display-status/**").permitAll()
                        .requestMatchers(HttpMethod.GET, "/api/system/info", "/api/system/settings").permitAll()
                        .requestMatchers("/actuator/health", "/actuator/health/**", "/error").permitAll()

                        // Role-Based Endpoints: Meeting booking and room issue reporting allowed for EMPLOYEE, ORGANIZER, SUPPORT_STAFF, ADMIN (and KIOSK for doorway tablets)
                        // NOTE: Must be declared BEFORE POST /api/rooms/** (ADMIN-only) so /api/rooms/*/issues is reachable!
                        .requestMatchers(HttpMethod.POST, "/api/meetings", "/api/rooms/*/issues").hasAnyRole("EMPLOYEE", "ORGANIZER", "SUPPORT_STAFF", "ADMIN", "KIOSK")
                        .requestMatchers(HttpMethod.POST, "/api/meetings/**").hasAnyRole("EMPLOYEE", "ORGANIZER", "SUPPORT_STAFF", "ADMIN")
                        .requestMatchers(HttpMethod.POST, "/api/staff/shifts").hasAnyRole("ADMIN", "SUPPORT_STAFF")
                        .requestMatchers(HttpMethod.DELETE, "/api/staff/shifts/**").hasAnyRole("ADMIN", "SUPPORT_STAFF")
                        .requestMatchers(HttpMethod.PUT, "/api/meetings/**").hasAnyRole("EMPLOYEE", "ORGANIZER", "ADMIN")
                        .requestMatchers(HttpMethod.PATCH, "/api/meetings/*/check-in", "/api/meetings/*/end-early").hasAnyRole("EMPLOYEE", "ORGANIZER", "SUPPORT_STAFF", "ADMIN", "KIOSK")
                        .requestMatchers(HttpMethod.PATCH, "/api/meetings/*/cancel", "/api/meetings/recurring/*/cancel", "/api/meetings/*/attendee/*/rsvp", "/api/operations/housekeeping/*/status").hasAnyRole("EMPLOYEE", "ORGANIZER", "SUPPORT_STAFF", "ADMIN")
                        .requestMatchers(HttpMethod.PATCH, "/api/operations/catering/*/status").hasAnyRole("ADMIN", "SUPPORT_STAFF")

                        // Role-Based Endpoints: Admin Only operations
                        .requestMatchers("/actuator/**").hasRole("ADMIN")
                        .requestMatchers("/api/analytics/**", "/api/audit-logs/**", "/api/developer/**").hasRole("ADMIN")
                        .requestMatchers(HttpMethod.POST, "/api/notifications/digest/run", "/api/notifications/escalations/run", "/api/operations/vendors/**", "/api/governance/policy-rules/**", "/api/privacy/retention-purge").hasRole("ADMIN")
                        .requestMatchers(HttpMethod.PUT, "/api/operations/vendors/**", "/api/security/sso-config").hasRole("ADMIN")
                        .requestMatchers(HttpMethod.DELETE, "/api/operations/vendors/**", "/api/governance/policy-rules/**").hasRole("ADMIN")
                        .requestMatchers(HttpMethod.POST, "/api/rooms/**", "/api/materials/**", "/api/staff/**", "/api/users/**", "/api/departments/**", "/api/telegram/templates/**", "/api/telegram/validate-token", "/api/telegram/test").hasRole("ADMIN")
                        .requestMatchers(HttpMethod.PUT, "/api/rooms/**", "/api/materials/**", "/api/staff/**", "/api/users/**", "/api/departments/**", "/api/telegram/templates/**", "/api/telegram/config").hasRole("ADMIN")
                        .requestMatchers(HttpMethod.GET, "/api/telegram/config").hasRole("ADMIN")
                        .requestMatchers(HttpMethod.DELETE, "/api/rooms/**", "/api/materials/**", "/api/staff/**", "/api/users/**", "/api/departments/**").hasRole("ADMIN")
                        .requestMatchers(HttpMethod.PATCH, "/api/meetings/*/approve", "/api/meetings/*/reject", "/api/users/**", "/api/issues/*/status").hasRole("ADMIN")

                        // All other API endpoints require authentication
                        .requestMatchers("/api/**").authenticated()
                        .anyRequest().permitAll()
                )
                .addFilterBefore(jwtAuthenticationFilter, UsernamePasswordAuthenticationFilter.class);

        return http.build();
    }

    @Bean
    public CorsConfigurationSource corsConfigurationSource() {
        CorsConfiguration configuration = new CorsConfiguration();
        List<String> origins = Arrays.stream(allowedOriginsConfig.split(","))
                .map(s -> s != null ? s.trim() : "")
                .filter(s -> !s.isEmpty())
                .toList();
        configuration.setAllowedOrigins(origins);
        configuration.setAllowedMethods(Arrays.asList("GET", "POST", "PUT", "DELETE", "PATCH", "OPTIONS"));
        configuration.setAllowedHeaders(List.of("*"));
        configuration.setExposedHeaders(Arrays.asList("Authorization", "Content-Type"));
        configuration.setAllowCredentials(true);
        configuration.setMaxAge(3600L);

        UrlBasedCorsConfigurationSource source = new UrlBasedCorsConfigurationSource();
        source.registerCorsConfiguration("/**", configuration);
        return source;
    }
}

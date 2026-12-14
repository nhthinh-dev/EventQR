package com.eventqr.backend.security;

import lombok.RequiredArgsConstructor;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.security.config.Customizer;
import org.springframework.web.cors.CorsConfiguration;
import org.springframework.web.cors.CorsConfigurationSource;
import org.springframework.web.cors.UrlBasedCorsConfigurationSource;
import java.util.List;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.HttpMethod;
import org.springframework.security.authentication.AuthenticationManager;
import org.springframework.security.config.annotation.authentication.configuration.AuthenticationConfiguration;
import org.springframework.security.config.annotation.method.configuration.EnableMethodSecurity;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.annotation.web.configuration.EnableWebSecurity;
import org.springframework.security.config.annotation.web.configurers.AbstractHttpConfigurer;
import org.springframework.security.config.annotation.web.configurers.HeadersConfigurer;
import org.springframework.security.config.http.SessionCreationPolicy;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.security.web.authentication.UsernamePasswordAuthenticationFilter;

@Configuration
@EnableWebSecurity
@EnableMethodSecurity
@RequiredArgsConstructor
public class SecurityConfig {

    private final JwtAuthenticationFilter jwtAuthFilter;
    private final JwtAuthenticationEntryPoint unauthorizedHandler;
    private final JwtAccessDeniedHandler accessDeniedHandler;

    @Bean
    public SecurityFilterChain filterChain(HttpSecurity http, @Value("${app.security.hsts:true}") boolean hsts)
            throws Exception {
        if (!hsts) {
            http.headers(h -> h.httpStrictTransportSecurity(HeadersConfigurer.HstsConfig::disable));
        }
        http.csrf(AbstractHttpConfigurer::disable)            // API stateless dùng Bearer token → không cần CSRF
            .cors(Customizer.withDefaults())                   // bean CorsConfigurationSource bên dưới
            .exceptionHandling(exception -> exception
                .authenticationEntryPoint(unauthorizedHandler)
                .accessDeniedHandler(accessDeniedHandler)
            )
            .sessionManagement(session -> session.sessionCreationPolicy(SessionCreationPolicy.STATELESS))
            // Thứ tự quan trọng: luật đầu tiên khớp được áp dụng
            .authorizeHttpRequests(auth -> auth
                .requestMatchers("/error").permitAll()
                .requestMatchers(HttpMethod.POST, "/api/auth/login", "/api/auth/register").permitAll()
                .requestMatchers(HttpMethod.POST, "/api/auth/logout").authenticated()
                .requestMatchers(HttpMethod.GET, "/uploads/events/**").permitAll()    // chỉ ảnh sự kiện
                .requestMatchers("/v3/api-docs/**", "/swagger-ui/**", "/swagger-ui.html").permitAll() // prod tắt springdoc
                .requestMatchers("/api/admin/**").hasRole("ADMIN")
                .requestMatchers(HttpMethod.GET, "/api/files/checkins/**").hasAnyRole("ORGANIZER", "ADMIN")
                .requestMatchers(HttpMethod.GET, "/api/tickets/verify").hasRole("ORGANIZER")
                .requestMatchers(HttpMethod.POST, "/api/check-ins", "/api/check-ins/with-photo").hasRole("ORGANIZER")
                .requestMatchers("/api/organizer/**").hasRole("ORGANIZER")
                .requestMatchers(HttpMethod.GET, "/api/events/*/attendees").hasAnyRole("ORGANIZER", "ADMIN")
                .requestMatchers(HttpMethod.POST, "/api/events/*/book").hasRole("USER")
                .requestMatchers(HttpMethod.POST, "/api/events").hasRole("ADMIN")
                .requestMatchers(HttpMethod.PUT, "/api/events/*").hasRole("ADMIN")
                .requestMatchers(HttpMethod.DELETE, "/api/events/*").hasRole("ADMIN")
                .requestMatchers(HttpMethod.GET, "/api/events", "/api/events/*").hasAnyRole("USER", "ORGANIZER", "ADMIN")
                .requestMatchers("/api/tickets/**", "/api/bookings/**").hasRole("USER")
                .requestMatchers("/api/users/me", "/api/users/me/**").authenticated()
                .anyRequest().denyAll()                        // endpoint chưa khai báo → từ chối
            );

        http.addFilterBefore(jwtAuthFilter, UsernamePasswordAuthenticationFilter.class);
        return http.build();
    }

    /**
     * CORS trong chuỗi bảo mật (preflight được trả lời trước khi xét quyền). App di động không cần CORS; chỉ Flutter
     * web/dev. Không dùng cookie → allowCredentials=false, chỉ cho phép đúng các header app gửi.
     */
    @Bean
    public CorsConfigurationSource corsConfigurationSource(@Value("${app.cors.allowed-origins}") List<String> origins) {
        CorsConfiguration c = new CorsConfiguration();
        c.setAllowedOriginPatterns(origins.stream().map(String::trim).filter(o -> !o.isEmpty()).toList());
        c.setAllowedMethods(List.of("GET", "POST", "PUT", "DELETE", "OPTIONS"));
        c.setAllowedHeaders(List.of("Authorization", "Content-Type"));
        c.setAllowCredentials(false);
        c.setMaxAge(3600L);
        UrlBasedCorsConfigurationSource src = new UrlBasedCorsConfigurationSource();
        src.registerCorsConfiguration("/**", c);
        return src;
    }

    @Bean
    public AuthenticationManager authenticationManager(AuthenticationConfiguration authConfig) throws Exception {
        return authConfig.getAuthenticationManager();
    }

    @Bean
    public PasswordEncoder passwordEncoder() {
        // Cost 12; hash cũ (cost 10) vẫn đăng nhập được và được nâng cấp tự động (CustomUserDetailsService)
        return new BCryptPasswordEncoder(12);
    }
}

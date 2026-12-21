package com.brick.security;

import com.brick.profile.security.ProfileSessionFilter;
import com.brick.profile.service.ProfileSecurityService;
import com.fasterxml.jackson.databind.ObjectMapper;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.security.web.csrf.CsrfToken;
import org.springframework.security.web.csrf.CsrfFilter;
import org.springframework.web.filter.OncePerRequestFilter;
import java.io.IOException;
import org.springframework.security.web.authentication.UsernamePasswordAuthenticationFilter;
import lombok.RequiredArgsConstructor;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.core.env.Environment;
import org.springframework.core.env.Profiles;
import org.springframework.http.MediaType;
import org.springframework.security.authentication.AuthenticationManager;
import org.springframework.security.authentication.dao.DaoAuthenticationProvider;
import org.springframework.security.config.Customizer;
import org.springframework.security.config.annotation.authentication.configuration.AuthenticationConfiguration;
import org.springframework.security.config.annotation.method.configuration.EnableMethodSecurity;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.annotation.web.configuration.EnableWebSecurity;
import org.springframework.security.config.http.SessionCreationPolicy;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.web.AuthenticationEntryPoint;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.security.web.access.AccessDeniedHandler;
import org.springframework.security.web.context.HttpSessionSecurityContextRepository;
import org.springframework.security.web.context.SecurityContextRepository;
import org.springframework.security.web.access.expression.WebExpressionAuthorizationManager;
import org.springframework.security.web.csrf.CookieCsrfTokenRepository;
import org.springframework.security.web.csrf.CsrfTokenRequestAttributeHandler;
import org.springframework.web.cors.CorsConfiguration;
import org.springframework.web.cors.CorsConfigurationSource;
import org.springframework.web.cors.UrlBasedCorsConfigurationSource;

import java.util.List;

@Configuration
@EnableWebSecurity
@EnableMethodSecurity
@RequiredArgsConstructor
public class SecurityConfig {

    private final CustomUserDetailsService userDetailsService;
    private final PasswordEncoder passwordEncoder;
    private final ProfileSessionFilter profileSessionFilter;
    private final ProfileSecurityService profileSecurityService;
    private final Environment environment;

    @Value("${brick.cors.allowed-origins:${brick.calendar.google.app-base-url:http://localhost:8080}}")
    private String allowedOrigins;

    @Bean
    public DaoAuthenticationProvider authenticationProvider() {
        DaoAuthenticationProvider authProvider = new DaoAuthenticationProvider(userDetailsService);
        authProvider.setPasswordEncoder(passwordEncoder);
        return authProvider;
    }

    @Bean
    public AuthenticationManager authenticationManager(AuthenticationConfiguration config) throws Exception {
        return config.getAuthenticationManager();
    }

    @Bean
    public SecurityContextRepository securityContextRepository() {
        return new HttpSessionSecurityContextRepository();
    }

    @Bean
    public CorsConfigurationSource corsConfigurationSource() {
        CorsConfiguration config = new CorsConfiguration();
        List<String> origins = java.util.Arrays.stream(allowedOrigins.split(","))
                .map(String::trim)
                .filter(s -> !s.isBlank())
                .toList();
        config.setAllowedOriginPatterns(origins.isEmpty() ? List.of("http://localhost:8080") : origins);
        config.setAllowedMethods(List.of("GET", "POST", "PUT", "DELETE", "OPTIONS", "PATCH"));
        config.setAllowedHeaders(List.of("Authorization", "Content-Type", "Accept", "X-Requested-With", "X-XSRF-TOKEN"));
        config.setAllowCredentials(true);
        UrlBasedCorsConfigurationSource source = new UrlBasedCorsConfigurationSource();
        source.registerCorsConfiguration("/**", config);
        return source;
    }

    @Bean
    public SecurityFilterChain securityFilterChain(HttpSecurity http) throws Exception {
        CsrfTokenRequestAttributeHandler requestHandler = new CsrfTokenRequestAttributeHandler();
        boolean devProfileActive = environment.acceptsProfiles(Profiles.of("dev", "local", "test"))
                && Boolean.parseBoolean(environment.getProperty("brick.dev-portal.enabled", "false"));
        String[] csrfIgnoredPaths = devProfileActive
                ? new String[]{"/api/auth/login", "/api/shared/profile/*/verify", "/api/calendar/google/webhook", "/api/dev/**"}
                : new String[]{"/api/auth/login", "/api/shared/profile/*/verify", "/api/calendar/google/webhook"};

        boolean rateLimitEnabled = Boolean.parseBoolean(environment.getProperty("brick.rate-limit.enabled", "false"));
        int rateLimitMax = Integer.parseInt(environment.getProperty("brick.rate-limit.max-requests", "5"));
        long rateLimitWindowSeconds = Long.parseLong(environment.getProperty("brick.rate-limit.window-seconds", "3600"));
        int emailCheckMax = Integer.parseInt(environment.getProperty("brick.rate-limit.email-check-max-requests", "30"));
        long emailCheckWindow = Long.parseLong(environment.getProperty("brick.rate-limit.email-check-window-seconds", "3600"));
        SetupRateLimitFilter setupRateLimitFilter = new SetupRateLimitFilter(
                new ObjectMapper(), rateLimitEnabled, rateLimitMax, rateLimitWindowSeconds, emailCheckMax, emailCheckWindow);

        http
            .cors(Customizer.withDefaults())
            .authenticationProvider(authenticationProvider())
            .securityContext(context -> context.securityContextRepository(securityContextRepository()))
            .sessionManagement(session -> session
                .sessionCreationPolicy(SessionCreationPolicy.IF_REQUIRED)
                .maximumSessions(2)
            )
            .csrf(csrf -> csrf
                .csrfTokenRepository(CookieCsrfTokenRepository.withHttpOnlyFalse())
                .csrfTokenRequestHandler(requestHandler)
                .ignoringRequestMatchers(csrfIgnoredPaths)
            )
            .authorizeHttpRequests(auth -> {
                // Static resources & pages
                auth.requestMatchers(
                    "/",
                    "/index.html",
                    "/error",
                    "/error/**",
                    "/pages/error/**",
                    "/pages/login-register/**",
                    "/pages/login/**",
                    "/pages/register/**",
                    "/pages/legal/**",
                    "/terms",
                    "/terms-of-service",
                    "/privacy",
                    "/privacy-policy",
                    "/pages/dashboard/**",
                    "/pages/calendar/**",
                    "/pages/activity/**",
                    "/pages/tasks/**",
                    "/pages/overview/**",
                    "/pages/daily-update/**",
                    "/pages/discovery/**",
                    "/pages/inbox/**",
                    "/pages/projects/**",
                    "/pages/project/**",
                    "/pages/workspace/**",
                    "/pages/departments/**",
                    "/pages/teams/**",
                    "/workspace/departments/**",
                    "/workspace/teams/**",
                    "/workspace/employees/**",
                    "/pages/settings/**",
                    "/pages/profile-page/**",
                    "/pages/profile/**",
                    "/profile",
                    "/profile/",
                    "/profile/share",
                    "/share-profile",
                    "/my-profile",
                    "/my-profile/**",
                    "/shared/**",
                    "/api/shared/profile/**",
                    "/fragments/**",
                    "/assets/**",
                    "/*.png",
                    "/*.ico"
                ).permitAll();
                if (devProfileActive) {
                    auth.requestMatchers("/dev use/**", "/dev-use/**", "/api/dev/**", "/management", "/management/**", "/api/management/**")
                            .access(new WebExpressionAuthorizationManager("hasIpAddress('127.0.0.1') or hasIpAddress('::1') or hasIpAddress('0:0:0:0:0:0:0:1')"));
                }
                // Google Calendar callback & webhook (protected by one-time OAuth state / webhook channel token)
                auth.requestMatchers(
                    "/api/calendar/google/callback",
                    "/api/calendar/google/webhook"
                ).permitAll()
                // Authenticated setup endpoint for logged-in users creating an additional organization
                .requestMatchers("/api/setup/organizations").authenticated()
                // Public Auth, Provisioning & Health Endpoints
                .requestMatchers(
                    "/api/auth/login",
                    "/api/auth/csrf",
                    "/api/invitations/validate",
                    "/api/invitations/accept",
                    "/api/invitations/decline",
                    "/api/setup/**",
                    "/actuator/health",
                    "/actuator/info"
                ).permitAll()
                // Everything else (including /api/dashboard/**, /api/tasks/**, /api/calendar/**,
                // /api/settings/**, /api/workspace/**, /uploads/**, etc.) requires an authenticated session
                .anyRequest().authenticated();
            })
            .exceptionHandling(exceptions -> exceptions
                .authenticationEntryPoint(apiAuthenticationEntryPoint())
                .accessDeniedHandler(apiAccessDeniedHandler())
            )
            .addFilterBefore(setupRateLimitFilter, UsernamePasswordAuthenticationFilter.class)
            .addFilterAfter(profileSessionFilter, UsernamePasswordAuthenticationFilter.class)
            .addFilterAfter(csrfCookieFilter(), CsrfFilter.class)
            .logout(logout -> logout
                .logoutUrl("/api/auth/logout")
                .addLogoutHandler((request, response, authentication) -> profileSecurityService.revokeSessionOnLogout(request))
                .invalidateHttpSession(true)
                .deleteCookies("BRICK_SESSION", "XSRF-TOKEN")
                .logoutSuccessHandler((request, response, authentication) -> {
                    response.setStatus(HttpServletResponse.SC_OK);
                    response.setContentType(MediaType.APPLICATION_JSON_VALUE);
                    response.getWriter().write("{\"success\":true,\"message\":\"Logged out successfully\"}");
                })
            );

        return http.build();
    }

    private OncePerRequestFilter csrfCookieFilter() {
        return new OncePerRequestFilter() {
            @Override
            protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response, FilterChain filterChain)
                    throws ServletException, IOException {
                CsrfToken csrfToken = (CsrfToken) request.getAttribute(CsrfToken.class.getName());
                if (csrfToken != null) {
                    csrfToken.getToken();
                }
                filterChain.doFilter(request, response);
            }
        };
    }

    @Bean
    public AuthenticationEntryPoint apiAuthenticationEntryPoint() {
        return (request, response, authException) -> {
            String uri = request.getRequestURI();
            if (uri.startsWith("/api/")) {
                response.setStatus(HttpServletResponse.SC_UNAUTHORIZED);
                response.setContentType(MediaType.APPLICATION_JSON_VALUE);
                response.getWriter().write("{\"success\":false,\"message\":\"Authentication required to access this resource\"}");
            } else {
                response.sendRedirect("/pages/login-register/login/login.html");
            }
        };
    }

    @Bean
    public AccessDeniedHandler apiAccessDeniedHandler() {
        return (request, response, accessDeniedException) -> {
            String uri = request.getRequestURI();
            if (uri.startsWith("/api/")) {
                response.setStatus(HttpServletResponse.SC_FORBIDDEN);
                response.setContentType(MediaType.APPLICATION_JSON_VALUE);
                response.getWriter().write("{\"success\":false,\"message\":\"Access denied: insufficient permissions\"}");
            } else {
                response.sendRedirect("/pages/login-register/login/login.html?error=forbidden");
            }
        };
    }
}

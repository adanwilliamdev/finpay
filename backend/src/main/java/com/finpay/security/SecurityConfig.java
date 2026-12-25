package com.finpay.security;

import com.finpay.security.ratelimit.RateLimitFilter;
import com.finpay.security.ratelimit.TransactionRateLimitFilter;
import jakarta.servlet.DispatcherType;
import lombok.RequiredArgsConstructor;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.web.servlet.FilterRegistrationBean;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.HttpStatus;
import org.springframework.security.authentication.AuthenticationManager;
import org.springframework.security.authentication.dao.DaoAuthenticationProvider;
import org.springframework.security.config.Customizer;
import org.springframework.security.config.annotation.authentication.configuration.AuthenticationConfiguration;
import org.springframework.security.config.annotation.method.configuration.EnableMethodSecurity;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.annotation.web.configuration.EnableWebSecurity;
import org.springframework.security.config.http.SessionCreationPolicy;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.security.web.authentication.HttpStatusEntryPoint;
import org.springframework.security.web.authentication.UsernamePasswordAuthenticationFilter;
import org.springframework.security.web.csrf.CookieCsrfTokenRepository;
import org.springframework.security.web.csrf.CsrfFilter;
import org.springframework.security.web.csrf.CsrfTokenRequestAttributeHandler;
import org.springframework.security.web.util.matcher.RequestMatcher;
import org.springframework.web.filter.CorsFilter;

@Configuration
@EnableWebSecurity
@EnableMethodSecurity
@RequiredArgsConstructor
public class SecurityConfig {

    private final JwtAuthenticationFilter jwtAuthenticationFilter;
    private final RateLimitFilter rateLimitFilter;
    private final TransactionRateLimitFilter transactionRateLimitFilter;
    private final CustomUserDetailsService userDetailsService;

    /** Must match AuthCookies: the CSRF cookie is Secure unless local plain-HTTP development says otherwise. */
    @Value("${finpay.auth.cookie.secure:true}")
    private boolean cookieSecure;

    @Bean
    public SecurityFilterChain filterChain(HttpSecurity http) throws Exception {
        // The session now lives in cookies, which browsers attach on their own, so CSRF protection is
        // on. Layers: SameSite=Strict cookies (no cross-site sending) + double-submit token: the SPA
        // echoes the readable XSRF-TOKEN cookie in the X-XSRF-TOKEN header (axios does this itself).
        CookieCsrfTokenRepository csrfRepository = CookieCsrfTokenRepository.withHttpOnlyFalse();
        // The page lives at "/" while the API is under /api: a cookie scoped to /api would be
        // invisible to the SPA's JavaScript.
        csrfRepository.setCookiePath("/");
        csrfRepository.setCookieCustomizer(cookie -> cookie.secure(cookieSecure).sameSite("Strict"));

        // Requests that authenticate with an Authorization header carry no ambient credentials, so
        // there is nothing to forge (a foreign site cannot set that header without CORS approval).
        RequestMatcher bearerRequests = AuthCookies::hasBearerHeader;

        http
                .cors(Customizer.withDefaults())
                .csrf(csrf -> csrf
                        .csrfTokenRepository(new SameSiteCsrfTokenRepository(csrfRepository, cookieSecure))
                        .csrfTokenRequestHandler(new CsrfTokenRequestAttributeHandler())
                        // Pre-session endpoints: login/register have no session to abuse; refresh is
                        // only reachable with the Strict, /auth-scoped refresh cookie and its
                        // result cannot be read cross-origin; a forged logout is harmless.
                        .ignoringRequestMatchers("/auth/login", "/auth/register", "/auth/refresh", "/auth/logout",
                                "/auth/forgot-password", "/auth/reset-password", "/auth/verify-email")
                        .ignoringRequestMatchers(bearerRequests))
                .sessionManagement(session -> session.sessionCreationPolicy(SessionCreationPolicy.STATELESS))
                .authorizeHttpRequests(auth -> auth
                        // The servlet container answers a rejection made in the filter chain (a CSRF
                        // denial, an exception that escaped) with sendError(), which it serves by
                        // forwarding to /error: an ERROR dispatch that runs this chain AGAIN, now
                        // without the JWT filter (it skips error dispatches) and therefore anonymous.
                        // Requiring authentication there replaced the real status with an empty 401,
                        // which also made the SPA run a pointless refresh and then drop the session.
                        // /error only renders the status, reason phrase and path (no message, no
                        // stack trace: see server.error.* in application.yml).
                        .dispatcherTypeMatchers(DispatcherType.ERROR).permitAll()
                        // The swagger paths are only reachable when springdoc is enabled
                        // (SWAGGER_ENABLED / dev profile); otherwise they simply 404.
                        // /auth/me is deliberately NOT listed: it needs a valid session.
                        // /actuator/prometheus carries no credentials because Prometheus scrapes it over the
                        // compose network, where the backend is only reachable by our own containers. nginx
                        // and Caddy answer 404 for everything under /api/actuator except health, so it is
                        // not reachable from outside. NEVER publish the backend port directly (see
                        // docker-compose.yml) without also protecting this path.
                        .requestMatchers("/auth/login", "/auth/register", "/auth/refresh", "/auth/logout",
                                "/auth/forgot-password", "/auth/reset-password", "/auth/verify-email",
                                "/swagger-ui/**", "/v3/api-docs/**", "/actuator/health/**",
                                "/actuator/prometheus").permitAll()
                        .anyRequest().authenticated())
                // Without this, an unauthenticated request gets 403; the frontend relies on 401
                // (expired / revoked token) to send the user back to the login page.
                .exceptionHandling(ex -> ex.authenticationEntryPoint(new HttpStatusEntryPoint(HttpStatus.UNAUTHORIZED)))
                .authenticationProvider(authenticationProvider())
                // Writes the XSRF-TOKEN cookie on every response (the token is otherwise loaded lazily).
                .addFilterAfter(new CsrfCookieFilter(), CsrfFilter.class)
                // Right after CORS: throttled responses (429) must still carry the CORS headers.
                .addFilterAfter(rateLimitFilter, CorsFilter.class)
                .addFilterBefore(jwtAuthenticationFilter, UsernamePasswordAuthenticationFilter.class)
                // Needs the authenticated principal, so it goes right after the JWT filter
                // (this call must stay below the one that registers the JWT filter).
                .addFilterAfter(transactionRateLimitFilter, JwtAuthenticationFilter.class);

        return http.build();
    }

    /** The filter lives in the security chain only; stop Boot from also registering it as a servlet filter. */
    @Bean
    public FilterRegistrationBean<RateLimitFilter> rateLimitFilterRegistration(RateLimitFilter filter) {
        FilterRegistrationBean<RateLimitFilter> registration = new FilterRegistrationBean<>(filter);
        registration.setEnabled(false);
        return registration;
    }

    @Bean
    public FilterRegistrationBean<TransactionRateLimitFilter> transactionRateLimitFilterRegistration(
            TransactionRateLimitFilter filter) {
        FilterRegistrationBean<TransactionRateLimitFilter> registration = new FilterRegistrationBean<>(filter);
        registration.setEnabled(false);
        return registration;
    }

    @Bean
    public DaoAuthenticationProvider authenticationProvider() {
        DaoAuthenticationProvider provider = new DaoAuthenticationProvider();
        provider.setUserDetailsService(userDetailsService);
        provider.setPasswordEncoder(passwordEncoder());
        return provider;
    }

    @Bean
    public AuthenticationManager authenticationManager(AuthenticationConfiguration config) throws Exception {
        return config.getAuthenticationManager();
    }

    @Bean
    public PasswordEncoder passwordEncoder() {
        return new BCryptPasswordEncoder();
    }
}

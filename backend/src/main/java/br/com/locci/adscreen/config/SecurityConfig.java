package br.com.locci.adscreen.config;

import br.com.locci.adscreen.auth.filter.JwtAuthFilter;
import br.com.locci.adscreen.login.CentralLogin;
import br.com.locci.adscreen.login.CentralLoginHandler;
import br.com.locci.adscreen.organization.address.OrganizationAddress;
import br.com.locci.adscreen.user.service.DatabaseUserDetailsService;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.annotation.web.configurers.AbstractHttpConfigurer;
import org.springframework.security.config.http.SessionCreationPolicy;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.web.AuthenticationEntryPoint;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.security.web.access.intercept.AuthorizationFilter;
import org.springframework.security.web.authentication.UsernamePasswordAuthenticationFilter;

@Configuration
public class SecurityConfig {

    private final DatabaseUserDetailsService databaseUserDetailsService;
    private final JwtAuthFilter jwtAuthFilter;
    private final CentralLogin centralLogin;
    private final CentralLoginHandler centralLoginHandler;
    private final OrganizationAddress address;

    public SecurityConfig(
            DatabaseUserDetailsService databaseUserDetailsService,
            JwtAuthFilter jwtAuthFilter,
            CentralLogin centralLogin,
            CentralLoginHandler centralLoginHandler,
            OrganizationAddress address
    ) {
        this.address = address;
        this.databaseUserDetailsService = databaseUserDetailsService;
        this.jwtAuthFilter = jwtAuthFilter;
        this.centralLogin = centralLogin;
        this.centralLoginHandler = centralLoginHandler;
    }

    @Bean
    public SecurityFilterChain securityFilterChain(HttpSecurity http) throws Exception {
        http
            .csrf(AbstractHttpConfigurer::disable)
            .sessionManagement(session -> session
                .sessionCreationPolicy(SessionCreationPolicy.STATELESS)
            )
            .userDetailsService(databaseUserDetailsService)
            .authorizeHttpRequests(auth -> auth
                .requestMatchers(
                    "/",
                    "/auth/login",
                    "/logout",
                    "/landing/**",
                    "/activate",
                    "/activate/status",
                    "/tv/**",
                    "/login",
                    "/login/start",
                    "/platform/login",
                    "/error",
                    "/css/**",
                    "/js/**",
                    "/img/**",
                    "/favicon.ico",
                    "/fonts/**",
                    "/actuator/health",
                    "/actuator/info",
                    "/register",
                    "/register/address",
                    "/invite",
                    "/invite/*",
                    "/tickets/**",
                    "/vote/*",
                    "/vote/*/ballot",
                    "/send/*",
                    "/contact",
                    "/examples"
                ).permitAll()
                .requestMatchers("/platform/**").hasRole("SUPERADMIN")
                .requestMatchers("/admin/**").authenticated()
                // API usada só pela administração da plataforma; as telas dos clientes não passam por aqui
                .requestMatchers(
                    "/organizations/**",
                    "/users/**",
                    "/screens/**",
                    "/activation-sessions/**"
                ).hasRole("SUPERADMIN")
                .anyRequest().authenticated()
            )
            .exceptionHandling(ex -> ex
                .authenticationEntryPoint(authenticationEntryPoint())
            )
            .addFilterBefore(jwtAuthFilter, UsernamePasswordAuthenticationFilter.class)
            .addFilterBefore(new PanelAddressFilter(address), AuthorizationFilter.class)
            .formLogin(AbstractHttpConfigurer::disable)
            .logout(AbstractHttpConfigurer::disable);

        if (centralLogin.enabled()) {
            http.oauth2Login(login -> login
                .loginPage("/login")
                .successHandler(centralLoginHandler)
                .failureHandler(centralLoginHandler)
            );
        }

        return http.build();
    }

    @Bean
    public AuthenticationEntryPoint authenticationEntryPoint() {
        return (HttpServletRequest request, HttpServletResponse response,
                org.springframework.security.core.AuthenticationException authException) -> {
            boolean ownAddress = OrganizationAddress.currentId().isPresent();
            String redirectUrl = ownAddress ? request.getRequestURL().toString() : request.getRequestURI();
            String query = request.getQueryString();
            if (query != null) {
                redirectUrl += "?" + query;
            }
            String login = centralLogin.enabled() ? "/login/start"
                    : request.getRequestURI().startsWith("/platform") ? "/platform/login" : "/login";
            response.sendRedirect((ownAddress ? address.main() : "") + login + "?redirect=" + java.net.URLEncoder.encode(redirectUrl, "UTF-8"));
        };
    }

    @Bean
    public PasswordEncoder passwordEncoder() {
        return new BCryptPasswordEncoder();
    }
}

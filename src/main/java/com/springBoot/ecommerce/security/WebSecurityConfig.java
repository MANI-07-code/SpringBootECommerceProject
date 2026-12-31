package com.springBoot.ecommerce.security;

import com.springBoot.ecommerce.security.service.UserDetailsServiceImpl;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.security.authentication.AuthenticationManager;
import org.springframework.security.authentication.dao.DaoAuthenticationProvider;
import org.springframework.security.config.annotation.authentication.configuration.AuthenticationConfiguration;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.annotation.web.configuration.EnableWebSecurity;
import org.springframework.security.config.annotation.web.configurers.HeadersConfigurer;
import org.springframework.security.config.http.SessionCreationPolicy;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.security.web.authentication.UsernamePasswordAuthenticationFilter;

@Configuration
@EnableWebSecurity
@lombok.RequiredArgsConstructor
public class WebSecurityConfig {

    private final UserDetailsServiceImpl userDetailsService;
    private final AuthEntryPointJwt unauthorizedHandler;
    private final JwtUtils jwtUtils;
    private final Sessions sessions;

    @Bean
    
    public org.springframework.boot.web.servlet.FilterRegistrationBean<AuthTokenFilter> preventDoubleRegistration(AuthTokenFilter filter) {
        var registration = new org.springframework.boot.web.servlet.FilterRegistrationBean<>(filter);
        registration.setEnabled(false);
        return registration;
    }

    @Bean
    public AuthTokenFilter authenticationJwtTokenFilter(){
        return new AuthTokenFilter(jwtUtils,sessions,userDetailsService);
    }

    @Bean
    public DaoAuthenticationProvider authenticationProvider(){
        DaoAuthenticationProvider authenticationProvider = new DaoAuthenticationProvider(userDetailsService);
       authenticationProvider.setPasswordEncoder(passwordEncoder());
       return authenticationProvider;
    }

    @Bean
    public AuthenticationManager authenticationManager(AuthenticationConfiguration authConfig){
        return authConfig.getAuthenticationManager();
    }
    @Bean
    public PasswordEncoder passwordEncoder(){
        return  new BCryptPasswordEncoder();
    }

    @Bean
    public SecurityFilterChain filterChain(HttpSecurity http,
            @org.springframework.beans.factory.annotation.Value("${shop.metrics-token:}") String metricsToken) throws Exception{
        http.csrf(csrf -> csrf.csrfTokenRepository(
                new org.springframework.security.web.csrf.CookieCsrfTokenRepository())
                .ignoringRequestMatchers("/api/payments/webhook"))
                .exceptionHandling(exception ->exception.authenticationEntryPoint(unauthorizedHandler))
                .sessionManagement(session ->session.sessionCreationPolicy(
                        SessionCreationPolicy.STATELESS))
                .authorizeHttpRequests(auth -> auth
                    .dispatcherTypeMatchers(jakarta.servlet.DispatcherType.ERROR).permitAll()
                    .requestMatchers("/api/auth/csrf", "/api/auth/signin", "/api/auth/refresh", "/api/auth/signout", "/api/auth/signup",
                            "/api/auth/forgot-password","/api/auth/reset-password","/api/auth/request-verification",
                            "/api/auth/verify-email","/api/payments/webhook", "/actuator/health").permitAll()
                    .requestMatchers(org.springframework.http.HttpMethod.GET, "/api/public/**").permitAll()
                    .requestMatchers(org.springframework.http.HttpMethod.GET, "/api/carts", "/api/addresses").hasRole("ADMIN")
                    .requestMatchers("/api/admin/categories/*/product","/api/admin/products/*","/api/products/*/image").hasAnyRole("ADMIN","SELLER")
                    .requestMatchers("/api/admin/**", "/api/public/**", "/api/products/*/image").hasRole("ADMIN")
                    .requestMatchers("/api/**").authenticated()
                    .requestMatchers(org.springframework.http.HttpMethod.GET, "/actuator/prometheus").access((principal,context)->{
                        String header=context.getRequest().getHeader("Authorization");
                        boolean scrape=metricsToken.length()>=32 && header!=null && java.security.MessageDigest.isEqual(
                                ("Bearer "+metricsToken).getBytes(java.nio.charset.StandardCharsets.UTF_8),
                                header.getBytes(java.nio.charset.StandardCharsets.UTF_8));
                        return new org.springframework.security.authorization.AuthorizationDecision(scrape ||
                                principal.get().getAuthorities().stream().anyMatch(a->"ROLE_ADMIN".equals(a.getAuthority())));
                    })
                    .anyRequest().denyAll());
            http.authenticationProvider(authenticationProvider());
            http.addFilterBefore(authenticationJwtTokenFilter(), UsernamePasswordAuthenticationFilter.class);

            http.headers(headers -> headers.frameOptions(
                    HeadersConfigurer.FrameOptionsConfig::sameOrigin
            ));
            return http.build();
    }

}

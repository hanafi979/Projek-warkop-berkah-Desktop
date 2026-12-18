package com.warkop.api.security;

import com.warkop.api.service.JwtTokenService;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.HttpMethod;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.annotation.web.configurers.AbstractHttpConfigurer;
import org.springframework.security.config.http.SessionCreationPolicy;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.security.web.authentication.UsernamePasswordAuthenticationFilter;

@Configuration(proxyBeanMethods = false)
public class SecurityConfig {

    @Bean
    ApiSecurityErrorHandler apiSecurityErrorHandler() {
        return new ApiSecurityErrorHandler();
    }

    @Bean
    SecurityFilterChain apiSecurityFilterChain(HttpSecurity http, JwtTokenService jwtTokenService,
            ApiSecurityErrorHandler errors) throws Exception {
        http.csrf(AbstractHttpConfigurer::disable)
                .cors(AbstractHttpConfigurer::disable)
                .sessionManagement(session -> session.sessionCreationPolicy(SessionCreationPolicy.STATELESS))
                .formLogin(AbstractHttpConfigurer::disable)
                .httpBasic(AbstractHttpConfigurer::disable)
                .logout(AbstractHttpConfigurer::disable)
                .requestCache(AbstractHttpConfigurer::disable)
                .exceptionHandling(exceptions -> exceptions
                        .authenticationEntryPoint(errors)
                        .accessDeniedHandler(errors))
                .authorizeHttpRequests(authorize -> authorize
                        .requestMatchers(HttpMethod.GET, "/api/health").permitAll()
                        .requestMatchers(HttpMethod.POST, "/api/auth/login", "/api/auth/refresh").permitAll()
                        .requestMatchers(HttpMethod.POST, "/api/auth/logout").hasAnyRole("ADMIN", "KASIR")
                        .requestMatchers(HttpMethod.GET, "/api/dashboard/summary").hasAnyRole("ADMIN", "KASIR")
                        .requestMatchers(HttpMethod.GET, "/api/laporan/pendapatan/**").hasRole("ADMIN")
                        .requestMatchers("/api/pegawai", "/api/pegawai/**").hasRole("ADMIN")
                        .requestMatchers(HttpMethod.GET, "/api/kategori", "/api/kategori/**")
                        .hasAnyRole("ADMIN", "KASIR")
                        .requestMatchers(HttpMethod.POST, "/api/kategori", "/api/kategori/**").hasRole("ADMIN")
                        .requestMatchers(HttpMethod.PUT, "/api/kategori", "/api/kategori/**").hasRole("ADMIN")
                        .requestMatchers(HttpMethod.DELETE, "/api/kategori", "/api/kategori/**").hasRole("ADMIN")
                        .requestMatchers(HttpMethod.GET, "/api/produk", "/api/produk/**")
                        .hasAnyRole("ADMIN", "KASIR")
                        .requestMatchers(HttpMethod.POST, "/api/produk", "/api/produk/**").hasRole("ADMIN")
                        .requestMatchers(HttpMethod.PUT, "/api/produk", "/api/produk/**").hasRole("ADMIN")
                        .requestMatchers(HttpMethod.DELETE, "/api/produk", "/api/produk/**").hasRole("ADMIN")
                        .requestMatchers(HttpMethod.GET, "/api/penjualan", "/api/penjualan/**")
                        .hasAnyRole("ADMIN", "KASIR")
                        .requestMatchers(HttpMethod.POST, "/api/penjualan", "/api/penjualan/**")
                        .hasAnyRole("ADMIN", "KASIR")
                        .anyRequest().denyAll())
                .addFilterBefore(new JwtAuthenticationFilter(jwtTokenService, errors),
                        UsernamePasswordAuthenticationFilter.class);
        return http.build();
    }
}

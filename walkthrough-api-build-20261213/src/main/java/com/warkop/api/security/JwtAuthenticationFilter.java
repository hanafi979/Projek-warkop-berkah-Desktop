package com.warkop.api.security;

import com.warkop.api.service.JwtTokenService;
import io.jsonwebtoken.Claims;
import io.jsonwebtoken.JwtException;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import java.io.IOException;
import java.util.List;
import java.util.Locale;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.context.SecurityContext;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.web.AuthenticationEntryPoint;
import org.springframework.web.filter.OncePerRequestFilter;

/** Authenticates bearer tokens; deliberately not a Spring bean to avoid servlet double-registration. */
public final class JwtAuthenticationFilter extends OncePerRequestFilter {
    private final JwtTokenService jwtTokenService;
    private final AuthenticationEntryPoint entryPoint;

    public JwtAuthenticationFilter(JwtTokenService jwtTokenService, AuthenticationEntryPoint entryPoint) {
        this.jwtTokenService = jwtTokenService;
        this.entryPoint = entryPoint;
    }

    @Override
    protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response,
            FilterChain filterChain) throws ServletException, IOException {
        String authorization = request.getHeader("Authorization");
        if (authorization == null) {
            filterChain.doFilter(request, response);
            return;
        }
        if (authorization.length() < 7 || !authorization.regionMatches(true, 0, "Bearer ", 0, 7)) {
            reject(request, response);
            return;
        }
        String token = authorization.substring(7).trim();
        if (token.isEmpty()) {
            reject(request, response);
            return;
        }

        final Claims claims;
        try {
            claims = jwtTokenService.validateAccessToken(token);
        } catch (JwtException | IllegalArgumentException ex) {
            SecurityContextHolder.clearContext();
            reject(request, response);
            return;
        }

        Integer idPegawai = ((Number) claims.get("idPegawai")).intValue();
        String role = claims.get("role", String.class).toLowerCase(Locale.ROOT);
        String sid = claims.get("sid", String.class);
        ApiPrincipal principal = new ApiPrincipal(idPegawai, role, sid);
        var authentication = new UsernamePasswordAuthenticationToken(
                principal, null, List.of(new SimpleGrantedAuthority("ROLE_" + role.toUpperCase(Locale.ROOT))));
        SecurityContext context = SecurityContextHolder.createEmptyContext();
        context.setAuthentication(authentication);
        SecurityContextHolder.setContext(context);
        filterChain.doFilter(request, response);
    }

    private void reject(HttpServletRequest request, HttpServletResponse response)
            throws IOException, ServletException {
        SecurityContextHolder.clearContext();
        entryPoint.commence(request, response,
                new org.springframework.security.authentication.BadCredentialsException("Bearer token tidak valid."));
    }
}

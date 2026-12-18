package com.warkop.api.security;

import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import java.io.IOException;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.web.AuthenticationEntryPoint;
import org.springframework.security.web.access.AccessDeniedHandler;

/** Writes the same timestamp/status/error/message shape used by GlobalExceptionHandler. */
public final class ApiSecurityErrorHandler implements AuthenticationEntryPoint, AccessDeniedHandler {
    private static final DateTimeFormatter TIMESTAMP = DateTimeFormatter.ISO_LOCAL_DATE_TIME;

    @Override
    public void commence(HttpServletRequest request, HttpServletResponse response,
            org.springframework.security.core.AuthenticationException exception)
            throws IOException, ServletException {
        write(response, HttpServletResponse.SC_UNAUTHORIZED, "Unauthorized",
                "Autentikasi diperlukan atau token tidak valid.", true);
    }

    @Override
    public void handle(HttpServletRequest request, HttpServletResponse response,
            AccessDeniedException exception) throws IOException, ServletException {
        write(response, HttpServletResponse.SC_FORBIDDEN, "Forbidden",
                "Anda tidak memiliki izin untuk mengakses sumber daya ini.", false);
    }

    private void write(HttpServletResponse response, int status, String error,
            String message, boolean bearerChallenge) throws IOException {
        response.setStatus(status);
        response.setCharacterEncoding("UTF-8");
        response.setContentType("application/json");
        if (bearerChallenge) response.setHeader("WWW-Authenticate", "Bearer");
        String timestamp = TIMESTAMP.format(LocalDateTime.now());
        response.getWriter().write("{\"timestamp\":\"" + timestamp
                + "\",\"status\":" + status + ",\"error\":\"" + error
                + "\",\"message\":\"" + message + "\"}");
    }
}

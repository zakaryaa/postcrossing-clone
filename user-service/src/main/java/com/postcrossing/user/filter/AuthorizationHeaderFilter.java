package com.postcrossing.user.filter;

import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;

import java.io.IOException;

/**
 * Filter to validate authorization headers from API Gateway
 * The API Gateway validates JWT and forwards user info as headers
 */
@Component
@Slf4j
public class AuthorizationHeaderFilter extends OncePerRequestFilter {

    private static final String USER_ID_HEADER = "X-User-Id";
    private static final String USER_ROLES_HEADER = "X-User-Roles";

    @Override
    protected void doFilterInternal(HttpServletRequest request,
                                    HttpServletResponse response,
                                    FilterChain filterChain) throws ServletException, IOException {

        String path = request.getRequestURI();

        // Skip filter for health check endpoint
        if (path.equals("/users/health")) {
            filterChain.doFilter(request, response);
            return;
        }

        // For all other endpoints, log the presence of auth headers
        String userId = request.getHeader(USER_ID_HEADER);
        String roles = request.getHeader(USER_ROLES_HEADER);

        if (userId != null) {
            log.debug("Request from user ID: {} with roles: {}", userId, roles);
        } else {
            log.warn("Request to {} without {} header", path, USER_ID_HEADER);
        }

        filterChain.doFilter(request, response);
    }
}

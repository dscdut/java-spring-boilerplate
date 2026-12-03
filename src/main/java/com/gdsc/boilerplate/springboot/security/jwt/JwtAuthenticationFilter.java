package com.gdsc.boilerplate.springboot.security.jwt;

import com.auth0.jwt.exceptions.JWTVerificationException;
import com.gdsc.boilerplate.springboot.exceptions.ApiErrorWriter;
import com.gdsc.boilerplate.springboot.exceptions.InvalidAuthenticationException;
import com.gdsc.boilerplate.springboot.security.dto.UserPrinciple;
import com.gdsc.boilerplate.springboot.security.service.UserDetailsServiceImpl;
import com.gdsc.boilerplate.springboot.security.utils.SecurityConstants;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import java.io.IOException;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.http.HttpStatus;
import org.springframework.security.authentication.BadCredentialsException;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.AuthenticationException;
import org.springframework.security.core.context.SecurityContext;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.web.authentication.WebAuthenticationDetailsSource;
import org.springframework.stereotype.Service;
import org.springframework.web.filter.OncePerRequestFilter;

@Slf4j
@Service
@RequiredArgsConstructor
public class JwtAuthenticationFilter extends OncePerRequestFilter {

    private final JwtTokenManager jwtTokenManager;

    private final UserDetailsServiceImpl userDetailsService;
    private final JwtAuthenticationEntryPoint entryPoint;
    private final ApiErrorWriter errors;

    @Override
    protected void doFilterInternal(
        HttpServletRequest req,
        HttpServletResponse res,
        FilterChain chain
    ) throws IOException, ServletException {
        final String requestURI = req.getRequestURI();

        if (
            "POST".equals(req.getMethod()) &&
            (requestURI.equals("/auth/login") ||
                requestURI.equals("/auth/register"))
        ) {
            chain.doFilter(req, res);
            return;
        }

        final String header = req.getHeader(SecurityConstants.HEADER_STRING);
        if (
            header != null && header.startsWith(SecurityConstants.TOKEN_PREFIX)
        ) {
            final String authToken = header.substring(
                SecurityConstants.TOKEN_PREFIX.length()
            );
            final Long userId;
            try {
                userId = jwtTokenManager.getUserIdFromToken(authToken);
            } catch (JWTVerificationException | IllegalArgumentException e) {
                SecurityContextHolder.clearContext();
                entryPoint.commence(
                    req,
                    res,
                    new BadCredentialsException("Invalid token", e)
                );
                return;
            }
            final SecurityContext securityContext =
                SecurityContextHolder.getContext();
            if (securityContext.getAuthentication() == null) {
                try {
                    final UserPrinciple userDetails =
                        userDetailsService.loadUserByUserId(userId);
                    final UsernamePasswordAuthenticationToken authentication =
                        new UsernamePasswordAuthenticationToken(
                            userDetails,
                            null,
                            userDetails.getAuthorities()
                        );
                    authentication.setDetails(
                        new WebAuthenticationDetailsSource().buildDetails(req)
                    );
                    securityContext.setAuthentication(authentication);
                } catch (
                    InvalidAuthenticationException
                    | AuthenticationException e
                ) {
                    SecurityContextHolder.clearContext();
                    entryPoint.commence(
                        req,
                        res,
                        new BadCredentialsException("Invalid token", e)
                    );
                    return;
                } catch (RuntimeException e) {
                    SecurityContextHolder.clearContext();
                    log.error("Unexpected authentication failure", e);
                    errors.write(
                        res,
                        HttpStatus.INTERNAL_SERVER_ERROR,
                        "INTERNAL_SERVER_ERROR",
                        "An unexpected error occurred"
                    );
                    return;
                }
            }
        }

        chain.doFilter(req, res);
    }
}

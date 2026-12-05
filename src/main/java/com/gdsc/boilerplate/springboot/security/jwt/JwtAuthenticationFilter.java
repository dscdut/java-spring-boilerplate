package com.gdsc.boilerplate.springboot.security.jwt;

import com.auth0.jwt.exceptions.JWTVerificationException;
import com.gdsc.boilerplate.springboot.configuration.SecurityProperties;
import com.gdsc.boilerplate.springboot.exceptions.ApiErrorWriter;
import com.gdsc.boilerplate.springboot.exceptions.ErrorCode;
import com.gdsc.boilerplate.springboot.exceptions.InvalidAuthenticationException;
import com.gdsc.boilerplate.springboot.security.dto.UserPrincipal;
import com.gdsc.boilerplate.springboot.security.service.UserDetailsServiceImpl;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import java.io.IOException;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.http.HttpMethod;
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
    private final JwtProperties jwtProperties;
    private final SecurityProperties securityProperties;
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
            HttpMethod.POST.matches(req.getMethod()) &&
            securityProperties.getPublicPostPaths().contains(requestURI)
        ) {
            chain.doFilter(req, res);
            return;
        }

        final String header = req.getHeader(jwtProperties.getHeaderName());
        final String tokenPrefix = jwtProperties.getTokenPrefix();
        if (header != null && header.startsWith(tokenPrefix)) {
            final String authToken = header.substring(tokenPrefix.length());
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
                    final UserPrincipal userDetails =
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
                        ErrorCode.INTERNAL_SERVER_ERROR
                    );
                    return;
                }
            }
        }

        chain.doFilter(req, res);
    }
}

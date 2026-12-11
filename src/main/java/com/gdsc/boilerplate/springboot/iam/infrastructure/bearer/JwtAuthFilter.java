package com.gdsc.boilerplate.springboot.iam.infrastructure.bearer;

import com.auth0.jwt.exceptions.JWTVerificationException;
import com.gdsc.boilerplate.springboot.iam.domain.exception.InvalidAuthException;
import com.gdsc.boilerplate.springboot.iam.infrastructure.persistence.UserRepository;
import com.gdsc.boilerplate.springboot.iam.infrastructure.token.JwtProperties;
import com.gdsc.boilerplate.springboot.iam.infrastructure.token.JwtTokens;
import com.gdsc.boilerplate.springboot.shared.http.error.ApiErrorWriter;
import com.gdsc.boilerplate.springboot.shared.http.error.PlatformErrorCode;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import java.io.IOException;
import java.util.List;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.http.HttpStatus;
import org.springframework.security.authentication.BadCredentialsException;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.AuthenticationException;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.context.SecurityContext;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.web.authentication.WebAuthenticationDetailsSource;
import org.springframework.security.web.util.matcher.RequestMatcher;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;

@Slf4j
@Component
@RequiredArgsConstructor
public class JwtAuthFilter extends OncePerRequestFilter {

    private final JwtTokens jwtTokens;
    private final JwtProperties jwtProperties;
    private final RequestMatcher publicPostRequestMatcher;
    private final UserRepository users;
    private final UnauthorizedHandler entryPoint;
    private final ApiErrorWriter errors;

    @Override
    protected boolean shouldNotFilter(HttpServletRequest request) {
        return publicPostRequestMatcher.matches(request);
    }

    @Override
    protected void doFilterInternal(
        HttpServletRequest req,
        HttpServletResponse res,
        FilterChain chain
    ) throws IOException, ServletException {
        final String header = req.getHeader(jwtProperties.getHeaderName());
        final String tokenPrefix = jwtProperties.getTokenPrefix();
        if (header != null && header.startsWith(tokenPrefix)) {
            final String authToken = header.substring(tokenPrefix.length());
            final Long userId;
            try {
                userId = jwtTokens.getUserIdFromToken(authToken);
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
                    final String role = users.findRoleNameByUserId(userId)
                        .orElseThrow(InvalidAuthException::new);
                    final UsernamePasswordAuthenticationToken authentication =
                        UsernamePasswordAuthenticationToken.authenticated(
                            userId,
                            null,
                            List.of(new SimpleGrantedAuthority(role))
                        );
                    authentication.setDetails(
                        new WebAuthenticationDetailsSource().buildDetails(req)
                    );
                    securityContext.setAuthentication(authentication);
                } catch (
                    InvalidAuthException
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
                        PlatformErrorCode.INTERNAL_SERVER_ERROR
                    );
                    return;
                }
            }
        }

        chain.doFilter(req, res);
    }
}

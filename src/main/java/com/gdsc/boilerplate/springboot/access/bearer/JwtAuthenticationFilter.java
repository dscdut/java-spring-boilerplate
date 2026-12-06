package com.gdsc.boilerplate.springboot.access.bearer;

import com.auth0.jwt.exceptions.JWTVerificationException;
import com.gdsc.boilerplate.springboot.access.error.InvalidAuthenticationException;
import com.gdsc.boilerplate.springboot.access.token.JwtProperties;
import com.gdsc.boilerplate.springboot.access.token.JwtTokenManager;
import com.gdsc.boilerplate.springboot.account.contract.AccountLookup;
import com.gdsc.boilerplate.springboot.account.contract.Identity;
import com.gdsc.boilerplate.springboot.platform.http.error.ApiErrorWriter;
import com.gdsc.boilerplate.springboot.platform.http.error.PlatformErrorCode;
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
public class JwtAuthenticationFilter extends OncePerRequestFilter {

    private final JwtTokenManager jwtTokenManager;
    private final JwtProperties jwtProperties;
    private final RequestMatcher publicPostRequestMatcher;
    private final AccountLookup accountLookup;
    private final JwtAuthenticationEntryPoint entryPoint;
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
                    final Identity identity = accountLookup
                        .findIdentityById(userId)
                        .orElseThrow(InvalidAuthenticationException::new);
                    final UsernamePasswordAuthenticationToken authentication =
                        UsernamePasswordAuthenticationToken.authenticated(
                            identity,
                            null,
                            List.of(
                                new SimpleGrantedAuthority(identity.role())
                            )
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
                        PlatformErrorCode.INTERNAL_SERVER_ERROR
                    );
                    return;
                }
            }
        }

        chain.doFilter(req, res);
    }
}

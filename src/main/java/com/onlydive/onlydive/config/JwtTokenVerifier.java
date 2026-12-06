package com.onlydive.onlydive.config;

import com.google.common.base.Strings;
import com.google.common.net.HttpHeaders;
import io.jsonwebtoken.Claims;
import io.jsonwebtoken.JwtException;
import io.jsonwebtoken.Jwts;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import lombok.RequiredArgsConstructor;
import org.jetbrains.annotations.NotNull;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.web.filter.OncePerRequestFilter;

import javax.crypto.SecretKey;
import java.io.IOException;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;

@RequiredArgsConstructor
public class JwtTokenVerifier extends OncePerRequestFilter {
    private final SecretKey secretKey;

    /**this filter takes the header with the token, checks its signature and expiration time.
     * Then it takes the user data and authorities from it and sends it to the security context holder.
     * An invalid or expired token leaves the request unauthenticated, so protected endpoints
     * answer 401 (see SecurityConfig) and the frontend can refresh the token.
     *
     * @param request : HttpServletRequest
     * @param response : HttpServletResponse
     * @param filterChain : FilterChain
     */
    @Override
    protected void doFilterInternal(HttpServletRequest request,
                                    @NotNull HttpServletResponse response,
                                    @NotNull FilterChain filterChain) throws ServletException, IOException {

        String authorization = request.getHeader(HttpHeaders.AUTHORIZATION);
        if (Strings.isNullOrEmpty(authorization) || !authorization.startsWith("Bearer ")){
            filterChain.doFilter(request, response);
            return;
        }

        String token = authorization.substring("Bearer ".length());

        try {
            // parseSignedClaims checks the signature and rejects expired tokens
            Claims claims = Jwts.parser()
                    .verifyWith(secretKey).build()
                    .parseSignedClaims(token)
                    .getPayload();

            Authentication auth = new UsernamePasswordAuthenticationToken(
                    claims.getSubject(), null, readAuthorities(claims)
            );
            SecurityContextHolder.getContext().setAuthentication(auth);
        } catch (JwtException | IllegalArgumentException e) {
            SecurityContextHolder.clearContext();
        }

        filterChain.doFilter(request, response);
    }

    /** authorities are stored as a list of strings; older tokens stored {"authority": "..."} maps */
    private Set<SimpleGrantedAuthority> readAuthorities(Claims claims) {
        List<?> auths = claims.get("authorities", List.class);
        if (auths == null) return Set.of();
        return auths.stream()
                .map(a -> a instanceof Map<?, ?> m ? String.valueOf(m.get("authority")) : String.valueOf(a))
                .map(SimpleGrantedAuthority::new)
                .collect(Collectors.toSet());
    }
}

package com.personnel.security;

import com.personnel.common.LogMasker;
import com.personnel.entity.AppUser;
import io.jsonwebtoken.Claims;
import io.jsonwebtoken.JwtException;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.HttpHeaders;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.web.authentication.WebAuthenticationDetailsSource;
import org.springframework.stereotype.Component;
import org.springframework.util.StringUtils;
import org.springframework.web.filter.OncePerRequestFilter;

import javax.servlet.FilterChain;
import javax.servlet.ServletException;
import javax.servlet.http.HttpServletRequest;
import javax.servlet.http.HttpServletResponse;
import java.io.IOException;
import java.time.Instant;

@Component
public class JwtAuthenticationFilter extends OncePerRequestFilter {

    private static final Logger log = LoggerFactory.getLogger(JwtAuthenticationFilter.class);
    private static final String LOGOUT_PATH = "/api/auth/logout";

    private final JwtService jwtService;
    private final TokenBlacklist tokenBlacklist;
    private final UserPermissionService permissionService;

    public JwtAuthenticationFilter(JwtService jwtService,
                                   TokenBlacklist tokenBlacklist,
                                   UserPermissionService permissionService) {
        this.jwtService = jwtService;
        this.tokenBlacklist = tokenBlacklist;
        this.permissionService = permissionService;
    }

    @Override
    protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response, FilterChain filterChain)
            throws ServletException, IOException {
        String header = request.getHeader(HttpHeaders.AUTHORIZATION);
        if (!StringUtils.hasText(header) || !header.startsWith("Bearer ")) {
            filterChain.doFilter(request, response);
            return;
        }
        String token = header.substring(7).trim();
        try {
            Claims claims = jwtService.parse(token);
            Long userId = Long.valueOf(claims.getSubject());
            boolean blacklisted = tokenBlacklist.contains(claims.getId());
            // 重复登出保持 204：已拉黑的 token 仅对 logout 路径放行认证
            if (blacklisted && !LOGOUT_PATH.equals(request.getRequestURI())) {
                filterChain.doFilter(request, response);
                return;
            }
            AppUser user = permissionService.findById(userId);
            if (user == null || !Boolean.TRUE.equals(user.getEnabled())) {
                filterChain.doFilter(request, response);
                return;
            }
            UserAuthorities authorities = permissionService.load(userId);
            Instant expiresAt = claims.getExpiration() == null ? null : claims.getExpiration().toInstant();
            LoginUser principal = new LoginUser(user.getId(), user.getUsername(), user.getPasswordHash(),
                    user.getDisplayName(), user.getEmployeeId(), user.getDepartmentId(),
                    Boolean.TRUE.equals(user.getMustChangePassword()), true,
                    authorities.getRoles(), authorities.getPermissions(),
                    claims.getId(), expiresAt);
            UsernamePasswordAuthenticationToken authentication =
                    new UsernamePasswordAuthenticationToken(principal, null, principal.getAuthorities());
            authentication.setDetails(new WebAuthenticationDetailsSource().buildDetails(request));
            SecurityContextHolder.getContext().setAuthentication(authentication);
        } catch (JwtException | IllegalArgumentException ex) {
            log.debug("invalid jwt: {}", LogMasker.mask(ex.getMessage()));
            SecurityContextHolder.clearContext();
        }
        filterChain.doFilter(request, response);
    }
}

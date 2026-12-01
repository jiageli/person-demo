package com.personnel.security;

import com.fasterxml.jackson.annotation.JsonIgnore;
import org.springframework.security.core.GrantedAuthority;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.userdetails.UserDetails;

import java.time.Instant;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Collections;
import java.util.List;

public class LoginUser implements UserDetails {

    private final Long id;
    private final String username;
    private final String passwordHash;
    private final String displayName;
    private final Long employeeId;
    private final Long departmentId;
    private final boolean mustChangePassword;
    private final boolean enabled;
    private final List<String> roles;
    private final List<String> permissions;
    private final String jti;
    private final Instant tokenExpiresAt;

    public LoginUser(Long id, String username, String passwordHash, String displayName,
                     Long employeeId, Long departmentId, boolean mustChangePassword, boolean enabled,
                     List<String> roles, List<String> permissions, String jti, Instant tokenExpiresAt) {
        this.id = id;
        this.username = username;
        this.passwordHash = passwordHash;
        this.displayName = displayName;
        this.employeeId = employeeId;
        this.departmentId = departmentId;
        this.mustChangePassword = mustChangePassword;
        this.enabled = enabled;
        this.roles = roles == null ? Collections.emptyList() : roles;
        this.permissions = permissions == null ? Collections.emptyList() : permissions;
        this.jti = jti;
        this.tokenExpiresAt = tokenExpiresAt;
    }

    public static LoginUser of(Long id, String username, String passwordHash, String displayName,
                               Long employeeId, Long departmentId, boolean mustChangePassword,
                               boolean enabled, UserAuthorities authorities) {
        return new LoginUser(id, username, passwordHash, displayName, employeeId, departmentId,
                mustChangePassword, enabled,
                authorities == null ? Collections.emptyList() : authorities.getRoles(),
                authorities == null ? Collections.emptyList() : authorities.getPermissions(),
                null, null);
    }

    public Long getId() {
        return id;
    }

    public String getDisplayName() {
        return displayName;
    }

    public Long getEmployeeId() {
        return employeeId;
    }

    public Long getDepartmentId() {
        return departmentId;
    }

    public boolean isMustChangePassword() {
        return mustChangePassword;
    }

    public List<String> getRoles() {
        return roles;
    }

    public List<String> getPermissions() {
        return permissions;
    }

    public String getJti() {
        return jti;
    }

    public Instant getTokenExpiresAt() {
        return tokenExpiresAt;
    }

    public boolean hasRole(String role) {
        return roles.contains(role);
    }

    public boolean hasPermission(String permission) {
        return permissions.contains(permission);
    }

    @Override
    @JsonIgnore
    public Collection<? extends GrantedAuthority> getAuthorities() {
        List<GrantedAuthority> result = new ArrayList<>(permissions.size());
        for (String permission : permissions) {
            result.add(new SimpleGrantedAuthority(permission));
        }
        return result;
    }

    @Override
    @JsonIgnore
    public String getPassword() {
        return passwordHash == null ? "" : passwordHash;
    }

    @Override
    public String getUsername() {
        return username;
    }

    @Override
    public boolean isAccountNonExpired() {
        return true;
    }

    @Override
    public boolean isAccountNonLocked() {
        return true;
    }

    @Override
    public boolean isCredentialsNonExpired() {
        return true;
    }

    @Override
    public boolean isEnabled() {
        return enabled;
    }
}

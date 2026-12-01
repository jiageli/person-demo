package com.personnel.security;

import com.personnel.entity.AppUser;
import com.personnel.entity.Permission;
import com.personnel.entity.Role;
import com.personnel.entity.RolePermission;
import com.personnel.entity.UserRole;
import com.personnel.mapper.AppUserMapper;
import com.personnel.mapper.PermissionMapper;
import com.personnel.mapper.RoleMapper;
import com.personnel.mapper.RolePermissionMapper;
import com.personnel.mapper.UserRoleMapper;
import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.stream.Collectors;

/**
 * 每请求从 DB 读取权限（带 60 秒本地缓存）。角色变更时 evict。
 */
@Service
public class UserPermissionService {

    private final UserRoleMapper userRoleMapper;
    private final RoleMapper roleMapper;
    private final RolePermissionMapper rolePermissionMapper;
    private final PermissionMapper permissionMapper;
    private final AppUserMapper appUserMapper;
    private final long ttlMillis;
    private final Map<Long, CacheEntry> cache = new ConcurrentHashMap<>();

    public UserPermissionService(UserRoleMapper userRoleMapper,
                                 RoleMapper roleMapper,
                                 RolePermissionMapper rolePermissionMapper,
                                 PermissionMapper permissionMapper,
                                 AppUserMapper appUserMapper,
                                 @Value("${security.permission-cache.ttl-seconds:60}") long ttlSeconds) {
        this.userRoleMapper = userRoleMapper;
        this.roleMapper = roleMapper;
        this.rolePermissionMapper = rolePermissionMapper;
        this.permissionMapper = permissionMapper;
        this.appUserMapper = appUserMapper;
        this.ttlMillis = ttlSeconds * 1000L;
    }

    public UserAuthorities load(Long userId) {
        if (userId == null) {
            return UserAuthorities.EMPTY;
        }
        CacheEntry entry = cache.get(userId);
        long now = System.currentTimeMillis();
        if (entry != null && entry.expiresAt > now) {
            return entry.authorities;
        }
        UserAuthorities loaded = loadFromDb(userId);
        cache.put(userId, new CacheEntry(loaded, now + ttlMillis));
        return loaded;
    }

    public void evict(Long userId) {
        if (userId != null) {
            cache.remove(userId);
        }
    }

    public AppUser findById(Long userId) {
        return appUserMapper.selectById(userId);
    }

    private UserAuthorities loadFromDb(Long userId) {
        List<UserRole> links = userRoleMapper.selectList(
                Wrappers.<UserRole>lambdaQuery().eq(UserRole::getUserId, userId));
        if (links.isEmpty()) {
            return UserAuthorities.EMPTY;
        }
        List<Long> roleIds = links.stream().map(UserRole::getRoleId).distinct().collect(Collectors.toList());
        List<Role> roles = roleMapper.selectBatchIds(roleIds);
        roles.sort((a, b) -> Long.compare(a.getId(), b.getId()));
        List<String> roleCodes = roles.stream().map(Role::getCode).collect(Collectors.toList());

        List<RolePermission> rolePermissions = rolePermissionMapper.selectList(
                Wrappers.<RolePermission>lambdaQuery().in(RolePermission::getRoleId, roleIds));
        if (rolePermissions.isEmpty()) {
            return new UserAuthorities(roleCodes, Collections.emptyList());
        }
        List<Long> permissionIds = rolePermissions.stream()
                .map(RolePermission::getPermissionId).distinct().collect(Collectors.toList());
        List<Permission> permissions = permissionMapper.selectBatchIds(permissionIds);
        List<String> permissionCodes = permissions.stream()
                .map(Permission::getCode).distinct().sorted().collect(Collectors.toList());
        return new UserAuthorities(roleCodes, new ArrayList<>(permissionCodes));
    }

    private static final class CacheEntry {
        private final UserAuthorities authorities;
        private final long expiresAt;

        private CacheEntry(UserAuthorities authorities, long expiresAt) {
            this.authorities = authorities;
            this.expiresAt = expiresAt;
        }
    }
}

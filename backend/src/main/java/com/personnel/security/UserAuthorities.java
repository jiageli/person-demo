package com.personnel.security;

import java.util.Collections;
import java.util.List;

/**
 * 权限/角色快照，来自 DB，缓存 60 秒。
 */
public class UserAuthorities {

    public static final UserAuthorities EMPTY =
            new UserAuthorities(Collections.emptyList(), Collections.emptyList());

    private final List<String> roles;
    private final List<String> permissions;

    public UserAuthorities(List<String> roles, List<String> permissions) {
        this.roles = roles;
        this.permissions = permissions;
    }

    public List<String> getRoles() {
        return roles;
    }

    public List<String> getPermissions() {
        return permissions;
    }
}

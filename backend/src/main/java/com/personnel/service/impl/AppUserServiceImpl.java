package com.personnel.service.impl;

import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import com.baomidou.mybatisplus.extension.service.impl.ServiceImpl;
import com.personnel.audit.Audited;
import com.personnel.common.BizException;
import com.personnel.common.ErrorCode;
import com.personnel.dto.ChangePasswordRequest;
import com.personnel.dto.LoginRequest;
import com.personnel.dto.LoginResponse;
import com.personnel.dto.MeResponse;
import com.personnel.dto.UserSummary;
import com.personnel.entity.AppUser;
import com.personnel.entity.Role;
import com.personnel.entity.UserRole;
import com.personnel.mapper.AppUserMapper;
import com.personnel.mapper.RoleMapper;
import com.personnel.mapper.UserRoleMapper;
import com.personnel.security.JwtService;
import com.personnel.security.LoginRateLimiter;
import com.personnel.security.LoginUser;
import com.personnel.security.TokenBlacklist;
import com.personnel.security.UserAuthorities;
import com.personnel.security.UserPermissionService;
import com.personnel.service.AppUserService;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;

@Service
public class AppUserServiceImpl extends ServiceImpl<AppUserMapper, AppUser> implements AppUserService {

    private final PasswordEncoder passwordEncoder;
    private final JwtService jwtService;
    private final LoginRateLimiter loginRateLimiter;
    private final TokenBlacklist tokenBlacklist;
    private final UserPermissionService permissionService;
    private final RoleMapper roleMapper;
    private final UserRoleMapper userRoleMapper;

    public AppUserServiceImpl(PasswordEncoder passwordEncoder,
                              JwtService jwtService,
                              LoginRateLimiter loginRateLimiter,
                              TokenBlacklist tokenBlacklist,
                              UserPermissionService permissionService,
                              RoleMapper roleMapper,
                              UserRoleMapper userRoleMapper) {
        this.passwordEncoder = passwordEncoder;
        this.jwtService = jwtService;
        this.loginRateLimiter = loginRateLimiter;
        this.tokenBlacklist = tokenBlacklist;
        this.permissionService = permissionService;
        this.roleMapper = roleMapper;
        this.userRoleMapper = userRoleMapper;
    }

    @Override
    public LoginResponse login(LoginRequest request, String ip) {
        String username = request.getUsername().trim();
        if (loginRateLimiter.isBlocked(username, ip)) {
            throw new BizException(ErrorCode.RATE_LIMITED, "登录失败次数过多，请 15 分钟后再试");
        }
        AppUser user = baseMapper.selectOne(
                Wrappers.<AppUser>lambdaQuery().eq(AppUser::getUsername, username));
        boolean valid = user != null
                && Boolean.TRUE.equals(user.getEnabled())
                && passwordEncoder.matches(request.getPassword(), user.getPasswordHash());
        if (!valid) {
            loginRateLimiter.onFailure(username, ip);
            // 统一文案，不区分账号是否存在
            throw new BizException(ErrorCode.UNAUTHORIZED, "用户名或密码错误");
        }
        loginRateLimiter.onSuccess(username, ip);
        UserAuthorities authorities = permissionService.load(user.getId());
        JwtService.JwtToken token = jwtService.generate(user.getId());
        LoginResponse response = new LoginResponse();
        response.setAccessToken(token.getToken());
        response.setTokenType("Bearer");
        response.setExpiresIn(jwtService.getExpiresInSeconds());
        response.setMustChangePassword(Boolean.TRUE.equals(user.getMustChangePassword()));
        response.setUser(new UserSummary(user.getId(), user.getUsername(), user.getDisplayName(),
                authorities.getRoles()));
        return response;
    }

    @Override
    public void logout(LoginUser user) {
        if (user != null && StringUtils.hasText(user.getJti()) && user.getTokenExpiresAt() != null) {
            tokenBlacklist.add(user.getJti(), user.getTokenExpiresAt());
        }
    }

    @Override
    public MeResponse current(LoginUser user) {
        AppUser appUser = baseMapper.selectById(user.getId());
        if (appUser == null || !Boolean.TRUE.equals(appUser.getEnabled())) {
            throw new BizException(ErrorCode.UNAUTHORIZED, "账号不存在或已禁用");
        }
        UserAuthorities authorities = permissionService.load(appUser.getId());
        MeResponse response = new MeResponse();
        response.setId(appUser.getId());
        response.setUsername(appUser.getUsername());
        response.setDisplayName(appUser.getDisplayName());
        response.setRoles(authorities.getRoles());
        response.setPermissions(authorities.getPermissions());
        response.setEmployeeId(appUser.getEmployeeId());
        response.setDepartmentId(appUser.getDepartmentId());
        response.setMustChangePassword(Boolean.TRUE.equals(appUser.getMustChangePassword()));
        return response;
    }

    @Override
    @Transactional
    @Audited(action = "CHANGE_PASSWORD", targetType = "USER", resultRole = "ignore", includeArgs = false)
    public void changePassword(LoginUser user, ChangePasswordRequest request) {
        AppUser appUser = baseMapper.selectById(user.getId());
        if (appUser == null) {
            throw new BizException(ErrorCode.UNAUTHORIZED, "账号不存在");
        }
        if (!passwordEncoder.matches(request.getOldPassword(), appUser.getPasswordHash())) {
            throw new BizException(ErrorCode.OLD_PASSWORD_MISMATCH, "旧密码不正确");
        }
        AppUser update = new AppUser();
        update.setId(appUser.getId());
        update.setPasswordHash(passwordEncoder.encode(request.getNewPassword()));
        update.setMustChangePassword(false);
        update.setUpdatedAt(LocalDateTime.now());
        baseMapper.updateById(update);
    }

    @Override
    @Transactional
    @Audited(action = "UPDATE_ROLE", targetType = "USER")
    public void updateRoles(Long userId, List<String> roleCodes) {
        AppUser user = baseMapper.selectById(userId);
        if (user == null) {
            throw new BizException(ErrorCode.NOT_FOUND, "用户不存在");
        }
        Set<String> codes = new LinkedHashSet<>();
        if (roleCodes != null) {
            for (String code : roleCodes) {
                if (StringUtils.hasText(code)) {
                    codes.add(code.trim().toUpperCase(Locale.ROOT));
                }
            }
        }
        List<Role> roles = Collections.emptyList();
        if (!codes.isEmpty()) {
            roles = roleMapper.selectList(
                    Wrappers.<Role>lambdaQuery().in(Role::getCode, new ArrayList<>(codes)));
            if (roles.size() != codes.size()) {
                throw new BizException(ErrorCode.NOT_FOUND, "角色不存在");
            }
        }
        userRoleMapper.delete(Wrappers.<UserRole>lambdaQuery().eq(UserRole::getUserId, userId));
        for (Role role : roles) {
            userRoleMapper.insert(new UserRole(userId, role.getId()));
        }
        permissionService.evict(userId);
    }
}

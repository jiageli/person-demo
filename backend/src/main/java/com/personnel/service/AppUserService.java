package com.personnel.service;

import com.baomidou.mybatisplus.extension.service.IService;
import com.personnel.dto.ChangePasswordRequest;
import com.personnel.dto.LoginRequest;
import com.personnel.dto.LoginResponse;
import com.personnel.dto.MeResponse;
import com.personnel.entity.AppUser;
import com.personnel.security.LoginUser;

import java.util.List;

public interface AppUserService extends IService<AppUser> {

    LoginResponse login(LoginRequest request, String ip);

    void logout(LoginUser user);

    MeResponse current(LoginUser user);

    void changePassword(LoginUser user, ChangePasswordRequest request);

    void updateRoles(Long userId, List<String> roleCodes);
}

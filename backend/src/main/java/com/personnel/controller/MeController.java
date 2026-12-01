package com.personnel.controller;

import com.personnel.dto.ChangePasswordRequest;
import com.personnel.dto.MeResponse;
import com.personnel.security.LoginUser;
import com.personnel.service.AppUserService;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import javax.validation.Valid;
import java.util.Collections;
import java.util.Map;

@RestController
@RequestMapping("/api/me")
public class MeController {

    private final AppUserService appUserService;

    public MeController(AppUserService appUserService) {
        this.appUserService = appUserService;
    }

    @GetMapping
    public MeResponse me(@AuthenticationPrincipal LoginUser user) {
        return appUserService.current(user);
    }

    @PutMapping("/password")
    public Map<String, String> changePassword(@AuthenticationPrincipal LoginUser user,
                                              @Valid @RequestBody ChangePasswordRequest request) {
        appUserService.changePassword(user, request);
        return Collections.singletonMap("message", "密码修改成功");
    }
}

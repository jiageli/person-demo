package com.personnel.controller;

import com.personnel.dto.UpdateRolesRequest;
import com.personnel.service.AppUserService;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import javax.validation.Valid;
import java.util.Collections;
import java.util.Map;

@RestController
@RequestMapping("/api/users")
public class UserController {

    private final AppUserService appUserService;

    public UserController(AppUserService appUserService) {
        this.appUserService = appUserService;
    }

    @PutMapping("/{id:\\d+}/roles")
    @PreAuthorize("hasAuthority('user:manage')")
    public Map<String, Object> updateRoles(@PathVariable Long id,
                                           @Valid @RequestBody UpdateRolesRequest request) {
        appUserService.updateRoles(id, request.getRoleCodes());
        return Collections.singletonMap("message", "角色已更新");
    }
}

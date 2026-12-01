package com.personnel.dto;

import javax.validation.constraints.NotBlank;
import javax.validation.constraints.NotNull;
import java.util.List;

public class UpdateRolesRequest {

    @NotNull(message = "roleCodes 不能为空")
    private List<@NotBlank(message = "角色编码不能为空") String> roleCodes;

    public List<String> getRoleCodes() {
        return roleCodes;
    }

    public void setRoleCodes(List<String> roleCodes) {
        this.roleCodes = roleCodes;
    }
}

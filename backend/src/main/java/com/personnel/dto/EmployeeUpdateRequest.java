package com.personnel.dto;

import javax.validation.constraints.Positive;

public class EmployeeUpdateRequest extends EmployeeCreateRequest {

    @Positive(message = "version 必须为正整数")
    private Integer version;

    public Integer getVersion() {
        return version;
    }

    public void setVersion(Integer version) {
        this.version = version;
    }
}

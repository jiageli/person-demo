package com.personnel.service;

import com.baomidou.mybatisplus.extension.service.IService;
import com.personnel.common.PageResponse;
import com.personnel.dto.EmployeeCreateRequest;
import com.personnel.dto.EmployeeQuery;
import com.personnel.dto.EmployeeResponse;
import com.personnel.dto.EmployeeUpdateRequest;
import com.personnel.dto.ExportResult;
import com.personnel.entity.Employee;
import com.personnel.security.LoginUser;

public interface EmployeeService extends IService<Employee> {

    PageResponse<EmployeeResponse> list(EmployeeQuery query, LoginUser user);

    EmployeeResponse get(Long id, LoginUser user);

    EmployeeResponse create(EmployeeCreateRequest request, LoginUser user);

    EmployeeResponse update(Long id, EmployeeUpdateRequest request, LoginUser user);

    EmployeeResponse delete(Long id, LoginUser user);

    EmployeeResponse restore(Long id, LoginUser user);

    ExportResult export(EmployeeQuery query, LoginUser user);
}

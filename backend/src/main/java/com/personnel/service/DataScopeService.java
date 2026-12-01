package com.personnel.service;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import com.personnel.common.BizException;
import com.personnel.common.ErrorCode;
import com.personnel.entity.Employee;
import com.personnel.mapper.EmployeeMapper;
import com.personnel.security.LoginUser;
import org.springframework.stereotype.Service;

import java.util.Objects;

/**
 * 数据范围：所有条件都追加到 LambdaQueryWrapper，禁止内存过滤。
 * ADMIN/HR 全部；MANAGER 本部门；EMPLOYEE 本人。
 */
@Service
public class DataScopeService {

    private final EmployeeMapper employeeMapper;

    public DataScopeService(EmployeeMapper employeeMapper) {
        this.employeeMapper = employeeMapper;
    }

    public boolean canReadAll(LoginUser user) {
        return user != null && (user.hasRole("ADMIN") || user.hasRole("HR"));
    }

    public boolean canReadDeleted(LoginUser user) {
        return canReadAll(user);
    }

    public void applyScope(LambdaQueryWrapper<Employee> wrapper, LoginUser user) {
        if (canReadAll(user)) {
            return;
        }
        if (user != null && user.hasRole("MANAGER")) {
            if (user.getDepartmentId() == null) {
                wrapper.eq(Employee::getId, -1L);
            } else {
                wrapper.eq(Employee::getDepartmentId, user.getDepartmentId());
            }
            return;
        }
        if (user != null && user.hasRole("EMPLOYEE")) {
            if (user.getEmployeeId() == null) {
                wrapper.eq(Employee::getId, -1L);
            } else {
                wrapper.eq(Employee::getId, user.getEmployeeId());
            }
            return;
        }
        wrapper.eq(Employee::getId, -1L);
    }

    /**
     * 单条记录越权校验：用带范围条件的 count 查询，不在内存里比较。
     */
    public void assertVisible(Long employeeId, LoginUser user) {
        LambdaQueryWrapper<Employee> wrapper = Wrappers.lambdaQuery();
        wrapper.eq(Employee::getId, employeeId);
        applyScope(wrapper, user);
        Long count = employeeMapper.selectCount(wrapper);
        if (count == null || count == 0L) {
            throw new BizException(ErrorCode.FORBIDDEN, "无权访问该员工数据");
        }
    }

    public void assertWritableDepartment(LoginUser user, Long departmentId) {
        if (canReadAll(user)) {
            return;
        }
        if (user != null && user.hasRole("MANAGER")
                && Objects.equals(user.getDepartmentId(), departmentId)) {
            return;
        }
        throw new BizException(ErrorCode.FORBIDDEN, "无权操作该部门的员工数据");
    }
}

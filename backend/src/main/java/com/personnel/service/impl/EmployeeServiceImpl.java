package com.personnel.service.impl;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.conditions.update.LambdaUpdateWrapper;
import com.baomidou.mybatisplus.core.metadata.IPage;
import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.baomidou.mybatisplus.extension.service.impl.ServiceImpl;
import com.personnel.audit.Audited;
import com.personnel.common.BizException;
import com.personnel.common.ErrorCode;
import com.personnel.common.PageResponse;
import com.personnel.common.TimeUtils;
import com.personnel.dto.EmployeeCreateRequest;
import com.personnel.dto.EmployeeQuery;
import com.personnel.dto.EmployeeResponse;
import com.personnel.dto.EmployeeUpdateRequest;
import com.personnel.dto.ExportResult;
import com.personnel.entity.Department;
import com.personnel.entity.Employee;
import com.personnel.mapper.DepartmentMapper;
import com.personnel.mapper.EmployeeMapper;
import com.personnel.security.LoginUser;
import com.personnel.service.DataScopeService;
import com.personnel.service.EmployeeService;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;

import java.nio.charset.StandardCharsets;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.stream.Collectors;

@Service
public class EmployeeServiceImpl extends ServiceImpl<EmployeeMapper, Employee> implements EmployeeService {

    private static final String STATUS_ACTIVE = "ACTIVE";
    private static final String STATUS_LEFT = "LEFT";
    private static final String CSV_HEADER =
            "employeeNo,name,department,title,email,phone,hiredOn,status";

    private final DataScopeService dataScopeService;
    private final DepartmentMapper departmentMapper;

    public EmployeeServiceImpl(DataScopeService dataScopeService, DepartmentMapper departmentMapper) {
        this.dataScopeService = dataScopeService;
        this.departmentMapper = departmentMapper;
    }

    @Override
    public PageResponse<EmployeeResponse> list(EmployeeQuery query, LoginUser user) {
        validatePaging(query.getPage(), query.getSize());
        LambdaQueryWrapper<Employee> wrapper = buildListWrapper(query, user);
        int page = query.getPage();
        int size = Math.min(query.getSize(), 100);
        IPage<Employee> result = baseMapper.selectPage(new Page<>(page, size), wrapper);
        Map<Long, String> departments = departmentNames();
        List<EmployeeResponse> items = result.getRecords().stream()
                .map(e -> toResponse(e, departments))
                .collect(Collectors.toList());
        return new PageResponse<>(items, result.getTotal(), page, size);
    }

    @Override
    public EmployeeResponse get(Long id, LoginUser user) {
        Employee employee = findActive(id);
        dataScopeService.assertVisible(id, user);
        return toResponse(employee);
    }

    @Override
    @Transactional
    @Audited(action = "CREATE", targetType = "EMPLOYEE")
    public EmployeeResponse create(EmployeeCreateRequest request, LoginUser user) {
        dataScopeService.assertWritableDepartment(user, request.getDepartmentId());
        assertDepartmentExists(request.getDepartmentId());
        String employeeNo = trim(request.getEmployeeNo());
        String email = normalizeEmail(request.getEmail());
        assertUnique(employeeNo, email, null);
        LocalDateTime now = TimeUtils.now();
        Employee employee = new Employee();
        employee.setEmployeeNo(employeeNo);
        employee.setName(trim(request.getName()));
        employee.setDepartmentId(request.getDepartmentId());
        employee.setTitle(trimToNull(request.getTitle()));
        employee.setEmail(email);
        employee.setPhone(trimToNull(request.getPhone()));
        employee.setHiredOn(request.getHiredOn());
        employee.setStatus(STATUS_ACTIVE);
        employee.setVersion(1);
        employee.setCreatedAt(now);
        employee.setUpdatedAt(now);
        try {
            baseMapper.insert(employee);
        } catch (DuplicateKeyException ex) {
            throw duplicate(ex);
        }
        return toResponse(employee);
    }

    @Override
    @Transactional
    @Audited(action = "UPDATE", targetType = "EMPLOYEE")
    public EmployeeResponse update(Long id, EmployeeUpdateRequest request, LoginUser user) {
        Employee existing = findActive(id);
        dataScopeService.assertVisible(id, user);
        dataScopeService.assertWritableDepartment(user, request.getDepartmentId());
        assertDepartmentExists(request.getDepartmentId());

        Integer currentVersion = existing.getVersion() == null ? 1 : existing.getVersion();
        if (request.getVersion() != null && !request.getVersion().equals(currentVersion)) {
            throw new BizException(ErrorCode.OPTIMISTIC_LOCK_CONFLICT, "数据已被他人修改，请刷新后重试");
        }
        String employeeNo = trim(request.getEmployeeNo());
        String email = normalizeEmail(request.getEmail());
        assertUnique(employeeNo, email, id);

        LocalDateTime now = TimeUtils.now();
        LambdaUpdateWrapper<Employee> update = Wrappers.lambdaUpdate();
        update.eq(Employee::getId, id)
                .eq(Employee::getVersion, currentVersion)
                .set(Employee::getEmployeeNo, employeeNo)
                .set(Employee::getName, trim(request.getName()))
                .set(Employee::getDepartmentId, request.getDepartmentId())
                .set(Employee::getTitle, trimToNull(request.getTitle()))
                .set(Employee::getEmail, email)
                .set(Employee::getPhone, trimToNull(request.getPhone()))
                .set(Employee::getHiredOn, request.getHiredOn())
                .set(Employee::getUpdatedAt, now)
                .set(Employee::getVersion, currentVersion + 1);
        int rows;
        try {
            rows = baseMapper.update(null, update);
        } catch (DuplicateKeyException ex) {
            throw duplicate(ex);
        }
        if (rows == 0) {
            throw new BizException(ErrorCode.OPTIMISTIC_LOCK_CONFLICT, "数据已被他人修改，请刷新后重试");
        }
        return toResponse(baseMapper.selectById(id));
    }

    @Override
    @Transactional
    @Audited(action = "DELETE", targetType = "EMPLOYEE", resultRole = "before")
    public EmployeeResponse delete(Long id, LoginUser user) {
        Employee existing = findActive(id);
        dataScopeService.assertVisible(id, user);
        LocalDateTime now = TimeUtils.now();
        LambdaUpdateWrapper<Employee> update = Wrappers.lambdaUpdate();
        update.eq(Employee::getId, id)
                .eq(Employee::getStatus, STATUS_ACTIVE)
                .set(Employee::getStatus, STATUS_LEFT)
                .set(Employee::getDeletedAt, now)
                .set(Employee::getUpdatedAt, now)
                .setSql("version = version + 1");
        int rows = baseMapper.update(null, update);
        if (rows == 0) {
            throw new BizException(ErrorCode.OPTIMISTIC_LOCK_CONFLICT, "数据已被他人修改，请刷新后重试");
        }
        return toResponse(baseMapper.selectById(id));
    }

    @Override
    @Transactional
    @Audited(action = "RESTORE", targetType = "EMPLOYEE")
    public EmployeeResponse restore(Long id, LoginUser user) {
        Employee existing = baseMapper.selectById(id);
        if (existing == null) {
            throw new BizException(ErrorCode.NOT_FOUND, "员工不存在");
        }
        if (!STATUS_LEFT.equals(existing.getStatus())) {
            throw new BizException(ErrorCode.EMPLOYEE_NOT_DELETED, "员工未被删除，无需恢复");
        }
        LocalDateTime now = TimeUtils.now();
        LambdaUpdateWrapper<Employee> update = Wrappers.lambdaUpdate();
        update.eq(Employee::getId, id)
                .eq(Employee::getStatus, STATUS_LEFT)
                .set(Employee::getStatus, STATUS_ACTIVE)
                .set(Employee::getDeletedAt, null)
                .set(Employee::getUpdatedAt, now)
                .setSql("version = version + 1");
        int rows = baseMapper.update(null, update);
        if (rows == 0) {
            throw new BizException(ErrorCode.EMPLOYEE_NOT_DELETED, "员工未被删除，无需恢复");
        }
        return toResponse(baseMapper.selectById(id));
    }

    @Override
    @Audited(action = "EXPORT", targetType = "EMPLOYEE", resultRole = "ignore")
    public ExportResult export(EmployeeQuery query, LoginUser user) {
        validatePaging(query.getPage(), query.getSize());
        LambdaQueryWrapper<Employee> wrapper = buildExportWrapper(query, user);
        List<Employee> employees = baseMapper.selectList(wrapper);
        Map<Long, String> departments = departmentNames();
        StringBuilder csv = new StringBuilder();
        csv.append('\uFEFF').append(CSV_HEADER).append('\n');
        for (Employee employee : employees) {
            csv.append(csv(employee.getEmployeeNo())).append(',')
                    .append(csv(employee.getName())).append(',')
                    .append(csv(departments.get(employee.getDepartmentId()))).append(',')
                    .append(csv(employee.getTitle())).append(',')
                    .append(csv(employee.getEmail())).append(',')
                    .append(csv(employee.getPhone())).append(',')
                    .append(employee.getHiredOn() == null ? "" : employee.getHiredOn().toString()).append(',')
                    .append(csv(employee.getStatus())).append('\n');
        }
        byte[] bytes = csv.toString().getBytes(StandardCharsets.UTF_8);
        String filename = "employees-" + LocalDate.now(TimeUtils.ZONE) + ".csv";
        return new ExportResult(bytes, employees.size(), filename);
    }

    private LambdaQueryWrapper<Employee> buildListWrapper(EmployeeQuery query, LoginUser user) {
        LambdaQueryWrapper<Employee> wrapper = baseQueryWrapper(query, user);
        String status = normalizeStatus(query.getStatus());
        if (STATUS_LEFT.equals(status) && !dataScopeService.canReadDeleted(user)) {
            throw new BizException(ErrorCode.FORBIDDEN, "无权查询已离职员工");
        }
        if (status != null) {
            wrapper.eq(Employee::getStatus, status);
        } else {
            wrapper.ne(Employee::getStatus, STATUS_LEFT);
        }
        wrapper.orderByDesc(Employee::getHiredOn).orderByDesc(Employee::getId);
        return wrapper;
    }

    private LambdaQueryWrapper<Employee> buildExportWrapper(EmployeeQuery query, LoginUser user) {
        LambdaQueryWrapper<Employee> wrapper = baseQueryWrapper(query, user);
        wrapper.ne(Employee::getStatus, STATUS_LEFT);
        wrapper.orderByDesc(Employee::getHiredOn).orderByDesc(Employee::getId);
        return wrapper;
    }

    private LambdaQueryWrapper<Employee> baseQueryWrapper(EmployeeQuery query, LoginUser user) {
        LambdaQueryWrapper<Employee> wrapper = Wrappers.lambdaQuery();
        if (StringUtils.hasText(query.getKeyword())) {
            String keyword = query.getKeyword().trim();
            if (keyword.length() > 50) {
                throw new BizException(ErrorCode.VALIDATION_FAILED, "关键字长度不能超过 50");
            }
            wrapper.and(w -> w.like(Employee::getEmployeeNo, keyword)
                    .or().like(Employee::getName, keyword)
                    .or().like(Employee::getEmail, keyword)
                    .or().like(Employee::getPhone, keyword));
        }
        if (query.getDepartmentId() != null) {
            wrapper.eq(Employee::getDepartmentId, query.getDepartmentId());
        }
        dataScopeService.applyScope(wrapper, user);
        return wrapper;
    }

    private String normalizeStatus(String status) {
        if (!StringUtils.hasText(status)) {
            return null;
        }
        String normalized = status.trim().toUpperCase(Locale.ROOT);
        if (!STATUS_ACTIVE.equals(normalized) && !STATUS_LEFT.equals(normalized)) {
            throw new BizException(ErrorCode.VALIDATION_FAILED, "status 仅支持 ACTIVE 或 LEFT");
        }
        return normalized;
    }

    private Employee findActive(Long id) {
        Employee employee = baseMapper.selectById(id);
        if (employee == null || STATUS_LEFT.equals(employee.getStatus())) {
            throw new BizException(ErrorCode.NOT_FOUND, "员工不存在");
        }
        return employee;
    }

    private void assertDepartmentExists(Long departmentId) {
        if (departmentId == null) {
            throw new BizException(ErrorCode.VALIDATION_FAILED, "部门不能为空");
        }
        Department department = departmentMapper.selectById(departmentId);
        if (department == null) {
            throw new BizException(ErrorCode.VALIDATION_FAILED, "部门不存在");
        }
    }

    private void assertUnique(String employeeNo, String email, Long excludeId) {
        LambdaQueryWrapper<Employee> byNo = Wrappers.lambdaQuery();
        // MySQL 默认大小写不敏感排序规则；H2 下用 LOWER 保持一致的唯一性语义
        byNo.apply("LOWER(employee_no) = {0}", employeeNo.toLowerCase(Locale.ROOT));
        if (excludeId != null) {
            byNo.ne(Employee::getId, excludeId);
        }
        if (baseMapper.selectCount(byNo) > 0) {
            throw new BizException(ErrorCode.EMPLOYEE_NO_DUPLICATED, "工号已存在");
        }
        LambdaQueryWrapper<Employee> byEmail = Wrappers.lambdaQuery();
        byEmail.eq(Employee::getEmail, email);
        if (excludeId != null) {
            byEmail.ne(Employee::getId, excludeId);
        }
        if (baseMapper.selectCount(byEmail) > 0) {
            throw new BizException(ErrorCode.EMAIL_DUPLICATED, "邮箱已存在");
        }
    }

    private BizException duplicate(DuplicateKeyException ex) {
        String message = ex.getMessage() == null ? "" : ex.getMessage().toLowerCase(Locale.ROOT);
        if (message.contains("employee_no") || message.contains("uk_employee_no")) {
            return new BizException(ErrorCode.EMPLOYEE_NO_DUPLICATED, "工号已存在");
        }
        if (message.contains("email") || message.contains("uk_email")) {
            return new BizException(ErrorCode.EMAIL_DUPLICATED, "邮箱已存在");
        }
        return new BizException(ErrorCode.VALIDATION_FAILED, "数据已存在");
    }

    private Map<Long, String> departmentNames() {
        List<Department> departments = departmentMapper.selectList(null);
        Map<Long, String> map = new HashMap<>();
        for (Department department : departments) {
            map.put(department.getId(), department.getName());
        }
        return map;
    }

    private EmployeeResponse toResponse(Employee employee) {
        Map<Long, String> departments = new HashMap<>();
        Department department = departmentMapper.selectById(employee.getDepartmentId());
        if (department != null) {
            departments.put(department.getId(), department.getName());
        }
        return toResponse(employee, departments);
    }

    private EmployeeResponse toResponse(Employee employee, Map<Long, String> departments) {
        EmployeeResponse response = new EmployeeResponse();
        response.setId(employee.getId());
        response.setEmployeeNo(employee.getEmployeeNo());
        response.setName(employee.getName());
        response.setDepartmentId(employee.getDepartmentId());
        response.setDepartmentName(departments.get(employee.getDepartmentId()));
        response.setTitle(employee.getTitle());
        response.setEmail(employee.getEmail());
        response.setPhone(employee.getPhone());
        response.setHiredOn(employee.getHiredOn());
        response.setStatus(employee.getStatus());
        response.setVersion(employee.getVersion());
        response.setDeletedAt(TimeUtils.toIsoOffset(employee.getDeletedAt()));
        response.setCreatedAt(TimeUtils.toIsoOffset(employee.getCreatedAt()));
        response.setUpdatedAt(TimeUtils.toIsoOffset(employee.getUpdatedAt()));
        return response;
    }

    private void validatePaging(int page, int size) {
        if (page < 1) {
            throw new BizException(ErrorCode.VALIDATION_FAILED, "page 必须从 1 开始");
        }
        if (size < 1) {
            throw new BizException(ErrorCode.VALIDATION_FAILED, "size 必须为正整数");
        }
    }

    private String trim(String value) {
        return value == null ? null : value.trim();
    }

    private String trimToNull(String value) {
        if (value == null) {
            return null;
        }
        String trimmed = value.trim();
        return trimmed.isEmpty() ? null : trimmed;
    }

    private String normalizeEmail(String email) {
        return email == null ? null : email.trim().toLowerCase(Locale.ROOT);
    }

    private String csv(String value) {
        if (value == null) {
            return "";
        }
        if (value.contains(",") || value.contains("\"") || value.contains("\n") || value.contains("\r")) {
            return "\"" + value.replace("\"", "\"\"") + "\"";
        }
        return value;
    }
}

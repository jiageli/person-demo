package com.personnel.controller;

import com.personnel.dto.EmployeeCreateRequest;
import com.personnel.dto.EmployeeQuery;
import com.personnel.dto.EmployeeResponse;
import com.personnel.dto.EmployeeUpdateRequest;
import com.personnel.dto.ExportResult;
import com.personnel.common.PageResponse;
import com.personnel.security.LoginUser;
import com.personnel.service.EmployeeService;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import javax.validation.Valid;
import java.net.URI;

@RestController
@RequestMapping("/api/employees")
public class EmployeeController {

    private final EmployeeService employeeService;

    public EmployeeController(EmployeeService employeeService) {
        this.employeeService = employeeService;
    }

    @GetMapping
    @PreAuthorize("hasAnyAuthority('employee:read','employee:read_self')")
    public PageResponse<EmployeeResponse> list(@AuthenticationPrincipal LoginUser user,
                                               @RequestParam(required = false) String keyword,
                                               @RequestParam(required = false) Long departmentId,
                                               @RequestParam(required = false) String status,
                                               @RequestParam(defaultValue = "1") int page,
                                               @RequestParam(defaultValue = "20") int size) {
        return employeeService.list(query(keyword, departmentId, status, page, size), user);
    }

    @PostMapping
    @PreAuthorize("hasAuthority('employee:write')")
    public ResponseEntity<EmployeeResponse> create(@AuthenticationPrincipal LoginUser user,
                                                   @Valid @RequestBody EmployeeCreateRequest request) {
        EmployeeResponse created = employeeService.create(request, user);
        return ResponseEntity.created(URI.create("/api/employees/" + created.getId())).body(created);
    }

    @GetMapping("/{id:\\d+}")
    @PreAuthorize("hasAnyAuthority('employee:read','employee:read_self')")
    public EmployeeResponse get(@AuthenticationPrincipal LoginUser user, @PathVariable Long id) {
        return employeeService.get(id, user);
    }

    @PutMapping("/{id:\\d+}")
    @PreAuthorize("hasAuthority('employee:write')")
    public EmployeeResponse update(@AuthenticationPrincipal LoginUser user,
                                   @PathVariable Long id,
                                   @Valid @RequestBody EmployeeUpdateRequest request) {
        return employeeService.update(id, request, user);
    }

    @DeleteMapping("/{id:\\d+}")
    @PreAuthorize("hasAuthority('employee:delete')")
    public ResponseEntity<Void> delete(@AuthenticationPrincipal LoginUser user, @PathVariable Long id) {
        employeeService.delete(id, user);
        return ResponseEntity.noContent().build();
    }

    @PostMapping("/{id:\\d+}/restore")
    @PreAuthorize("hasAuthority('employee:restore')")
    public EmployeeResponse restore(@AuthenticationPrincipal LoginUser user, @PathVariable Long id) {
        return employeeService.restore(id, user);
    }

    @GetMapping("/export")
    @PreAuthorize("hasAuthority('employee:export')")
    public ResponseEntity<byte[]> export(@AuthenticationPrincipal LoginUser user,
                                         @RequestParam(required = false) String keyword,
                                         @RequestParam(required = false) Long departmentId,
                                         @RequestParam(required = false) String status,
                                         @RequestParam(defaultValue = "1") int page,
                                         @RequestParam(defaultValue = "20") int size) {
        ExportResult result = employeeService.export(query(keyword, departmentId, status, page, size), user);
        HttpHeaders headers = new HttpHeaders();
        headers.setContentType(MediaType.parseMediaType("text/csv;charset=UTF-8"));
        headers.set(HttpHeaders.CONTENT_DISPOSITION,
                "attachment; filename=\"" + result.getFilename() + "\"");
        headers.setContentLength(result.getContent().length);
        headers.set("X-Content-Type-Options", "nosniff");
        return new ResponseEntity<>(result.getContent(), headers, org.springframework.http.HttpStatus.OK);
    }

    private EmployeeQuery query(String keyword, Long departmentId, String status, int page, int size) {
        EmployeeQuery query = new EmployeeQuery();
        query.setKeyword(keyword);
        query.setDepartmentId(departmentId);
        query.setStatus(status);
        query.setPage(page);
        query.setSize(size);
        return query;
    }
}

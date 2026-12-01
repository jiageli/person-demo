package com.personnel.service;

import com.baomidou.mybatisplus.extension.service.IService;
import com.personnel.dto.DepartmentResponse;
import com.personnel.entity.Department;

import java.util.List;

public interface DepartmentService extends IService<Department> {

    List<DepartmentResponse> listAll();
}

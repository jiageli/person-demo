package com.personnel.service.impl;

import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import com.baomidou.mybatisplus.extension.service.impl.ServiceImpl;
import com.personnel.dto.DepartmentResponse;
import com.personnel.entity.Department;
import com.personnel.mapper.DepartmentMapper;
import com.personnel.service.DepartmentService;
import org.springframework.stereotype.Service;

import java.util.List;
import java.util.stream.Collectors;

@Service
public class DepartmentServiceImpl extends ServiceImpl<DepartmentMapper, Department>
        implements DepartmentService {

    @Override
    public List<DepartmentResponse> listAll() {
        return baseMapper.selectList(Wrappers.<Department>lambdaQuery().orderByAsc(Department::getId))
                .stream()
                .map(d -> new DepartmentResponse(d.getId(), d.getName()))
                .collect(Collectors.toList());
    }
}

package com.brick.department.repository;

import com.brick.department.entity.DepartmentActivity;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.UUID;

public interface DepartmentActivityRepository extends JpaRepository<DepartmentActivity, UUID> {
    Page<DepartmentActivity> findByDepartmentIdAndOrganizationIdOrderByCreatedAtDesc(
            UUID departmentId, UUID organizationId, Pageable pageable);
}

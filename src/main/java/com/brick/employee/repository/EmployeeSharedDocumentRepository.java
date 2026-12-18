package com.brick.employee.repository;

import com.brick.employee.entity.EmployeeSharedDocument;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.UUID;

public interface EmployeeSharedDocumentRepository extends JpaRepository<EmployeeSharedDocument, UUID> {
    List<EmployeeSharedDocument> findByEmployeeIdOrderBySortOrderAsc(UUID employeeId);
    void deleteByEmployeeId(UUID employeeId);
}

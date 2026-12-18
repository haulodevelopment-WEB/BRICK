package com.brick.workspace.controller;

import com.brick.workspace.dto.WorkspaceDataDto;
import com.brick.workspace.service.WorkspaceService;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/workspace")
@RequiredArgsConstructor
public class WorkspaceController {

    private final WorkspaceService workspaceService;

    @GetMapping("/data")
    public ResponseEntity<WorkspaceDataDto> getWorkspaceData() {
        return ResponseEntity.ok(workspaceService.getWorkspaceData());
    }
}

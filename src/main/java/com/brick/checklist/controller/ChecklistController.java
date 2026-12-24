package com.brick.checklist.controller;

import com.brick.checklist.dto.ChecklistDtos.*;
import com.brick.checklist.service.ChecklistService;
import com.brick.common.response.ApiResponse;
import com.brick.dashboard.dto.PriorityTaskDto;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.util.List;
import java.util.UUID;

@RestController
@RequestMapping("/api/checklists")
@RequiredArgsConstructor
public class ChecklistController {

    private final ChecklistService checklistService;

    @GetMapping("/templates")
    public ResponseEntity<ApiResponse<List<ChecklistTemplateDto>>> listTemplates() {
        return ResponseEntity.ok(ApiResponse.success(checklistService.listTemplates()));
    }

    @GetMapping("/welcome")
    public ResponseEntity<ApiResponse<WelcomeChecklistResponse>> getWelcomeChecklist() {
        return ResponseEntity.ok(ApiResponse.success(checklistService.getWelcomeChecklist()));
    }

    @PostMapping("/welcome/dismiss")
    public ResponseEntity<ApiResponse<WelcomeChecklistResponse>> dismissWelcomeChecklist() {
        return ResponseEntity.ok(ApiResponse.success("Welcome checklist dismissed", checklistService.dismissWelcomeChecklist()));
    }

    @GetMapping
    public ResponseEntity<ApiResponse<List<ChecklistResponse>>> listChecklists(
            @RequestParam(value = "status", required = false) String status,
            @RequestParam(value = "projectId", required = false) UUID projectId,
            @RequestParam(value = "pinned", required = false) Boolean pinned,
            @RequestParam(value = "trash", required = false) Boolean trash,
            @RequestParam(value = "recurrence", required = false) String recurrence,
            @RequestParam(value = "q", required = false) String q
    ) {
        return ResponseEntity.ok(ApiResponse.success(
                checklistService.listChecklists(status, projectId, pinned, trash, recurrence, q)));
    }

    @PostMapping
    public ResponseEntity<ApiResponse<ChecklistResponse>> createChecklist(@RequestBody CreateChecklistRequest req) {
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(ApiResponse.success("Checklist created", checklistService.createChecklist(req)));
    }

    @GetMapping("/{id}")
    public ResponseEntity<ApiResponse<ChecklistResponse>> getChecklist(@PathVariable("id") UUID id) {
        return ResponseEntity.ok(ApiResponse.success(checklistService.getChecklist(id)));
    }

    @PutMapping("/{id}")
    public ResponseEntity<ApiResponse<ChecklistResponse>> updateChecklist(
            @PathVariable("id") UUID id,
            @RequestBody UpdateChecklistRequest req
    ) {
        return ResponseEntity.ok(ApiResponse.success("Checklist updated", checklistService.updateChecklist(id, req)));
    }

    @DeleteMapping("/{id}")
    public ResponseEntity<Void> deleteChecklist(@PathVariable("id") UUID id) {
        checklistService.deleteChecklist(id);
        return ResponseEntity.noContent().build();
    }

    @PostMapping("/{id}/restore")
    public ResponseEntity<ApiResponse<ChecklistResponse>> restoreChecklist(@PathVariable("id") UUID id) {
        return ResponseEntity.ok(ApiResponse.success("Checklist restored", checklistService.restoreChecklist(id)));
    }

    @PostMapping("/{id}/duplicate")
    public ResponseEntity<ApiResponse<ChecklistResponse>> duplicateChecklist(@PathVariable("id") UUID id) {
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(ApiResponse.success("Checklist duplicated", checklistService.duplicateChecklist(id)));
    }

    @PostMapping("/{id}/reset")
    public ResponseEntity<ApiResponse<ChecklistResponse>> manualReset(@PathVariable("id") UUID id) {
        return ResponseEntity.ok(ApiResponse.success("Checklist reset", checklistService.manualReset(id)));
    }

    @GetMapping("/{id}/history")
    public ResponseEntity<ApiResponse<List<ChecklistRunResponse>>> getHistory(@PathVariable("id") UUID id) {
        return ResponseEntity.ok(ApiResponse.success(checklistService.getHistory(id)));
    }

    @PostMapping("/{id}/items")
    public ResponseEntity<ApiResponse<ChecklistItemResponse>> addItem(
            @PathVariable("id") UUID id,
            @RequestBody ChecklistItemRequest req
    ) {
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(ApiResponse.success("Item added", checklistService.addItem(id, req)));
    }

    @PutMapping("/{id}/items/{itemId}")
    public ResponseEntity<ApiResponse<ChecklistItemResponse>> updateItem(
            @PathVariable("id") UUID id,
            @PathVariable("itemId") UUID itemId,
            @RequestBody ChecklistItemRequest req
    ) {
        return ResponseEntity.ok(ApiResponse.success("Item updated", checklistService.updateItem(id, itemId, req)));
    }

    @DeleteMapping("/{id}/items/{itemId}")
    public ResponseEntity<Void> deleteItem(@PathVariable("id") UUID id, @PathVariable("itemId") UUID itemId) {
        checklistService.deleteItem(id, itemId);
        return ResponseEntity.noContent().build();
    }

    @PutMapping("/{id}/items/reorder")
    public ResponseEntity<ApiResponse<ChecklistResponse>> reorderItems(
            @PathVariable("id") UUID id,
            @RequestBody ReorderItemsRequest req
    ) {
        return ResponseEntity.ok(ApiResponse.success("Items reordered", checklistService.reorderItems(id, req)));
    }

    @PostMapping("/{id}/items/{itemId}/convert-to-task")
    public ResponseEntity<ApiResponse<PriorityTaskDto>> convertItemToTask(
            @PathVariable("id") UUID id,
            @PathVariable("itemId") UUID itemId,
            @RequestBody(required = false) ConvertItemToTaskRequest req
    ) {
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(ApiResponse.success("Task created from checklist item", checklistService.convertItemToTask(id, itemId, req)));
    }
}

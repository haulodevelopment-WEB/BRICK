package com.brick.task.controller;

import com.brick.dashboard.dto.PriorityTaskDto;
import com.brick.task.dto.CreateTaskRequestDto;
import com.brick.task.dto.TaskOptionsDto;
import com.brick.task.dto.TaskSubtaskDto;
import com.brick.task.dto.TaskSubtaskRequestDto;
import com.brick.task.dto.UpdateTaskRequestDto;
import com.brick.task.service.TaskService;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.util.List;
import java.util.UUID;

@RestController
@RequestMapping("/api/tasks")
@RequiredArgsConstructor
public class TaskController {

    private final TaskService taskService;

    @PostMapping
    public ResponseEntity<PriorityTaskDto> createTask(@RequestBody CreateTaskRequestDto request) {
        return ResponseEntity.status(HttpStatus.CREATED).body(taskService.createTask(request));
    }

    @GetMapping("/options")
    public ResponseEntity<TaskOptionsDto> getTaskOptions() {
        return ResponseEntity.ok(taskService.getTaskOptions());
    }

    @GetMapping
    public ResponseEntity<List<PriorityTaskDto>> getTasks(@RequestParam(value = "column", required = false) String column) {
        return ResponseEntity.ok(taskService.getTasks(column));
    }

    @GetMapping("/{id}")
    public ResponseEntity<PriorityTaskDto> getTaskById(@PathVariable("id") UUID id) {
        return ResponseEntity.ok(taskService.getTaskById(id));
    }

    @PatchMapping("/{id}")
    public ResponseEntity<PriorityTaskDto> updateTask(
            @PathVariable("id") UUID id,
            @RequestBody UpdateTaskRequestDto request) {
        return ResponseEntity.ok(taskService.updateTask(id, request));
    }

    @DeleteMapping("/{id}")
    public ResponseEntity<Void> deleteTask(@PathVariable("id") UUID id) {
        taskService.deleteTask(id);
        return ResponseEntity.noContent().build();
    }

    @GetMapping("/{id}/subtasks")
    public ResponseEntity<List<TaskSubtaskDto>> listSubtasks(@PathVariable("id") UUID id) {
        return ResponseEntity.ok(taskService.listSubtasks(id));
    }

    @PostMapping("/{id}/subtasks")
    public ResponseEntity<TaskSubtaskDto> createSubtask(
            @PathVariable("id") UUID id,
            @RequestBody TaskSubtaskRequestDto request) {
        return ResponseEntity.status(HttpStatus.CREATED).body(taskService.createSubtask(id, request));
    }

    @PatchMapping("/{id}/subtasks/{subtaskId}")
    public ResponseEntity<TaskSubtaskDto> updateSubtask(
            @PathVariable("id") UUID id,
            @PathVariable("subtaskId") UUID subtaskId,
            @RequestBody TaskSubtaskRequestDto request) {
        return ResponseEntity.ok(taskService.updateSubtask(id, subtaskId, request));
    }

    @DeleteMapping("/{id}/subtasks/{subtaskId}")
    public ResponseEntity<Void> deleteSubtask(
            @PathVariable("id") UUID id,
            @PathVariable("subtaskId") UUID subtaskId) {
        taskService.deleteSubtask(id, subtaskId);
        return ResponseEntity.noContent().build();
    }
}

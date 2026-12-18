package com.brick.project.health;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.context.event.EventListener;
import org.springframework.stereotype.Component;

@Slf4j
@Component
@RequiredArgsConstructor
public class ProjectHealthEventListener {

    private final ProjectHealthService projectHealthService;

    @EventListener
    public void onProjectHealthRecalc(ProjectHealthRecalcEvent event) {
        if (event == null || event.projectId() == null) return;
        try {
            projectHealthService.recalculateInternal(event.projectId(), event.reason());
        } catch (Exception ex) {
            log.warn("Failed to recalculate health for project {}: {}", event.projectId(), ex.getMessage());
        }
    }
}

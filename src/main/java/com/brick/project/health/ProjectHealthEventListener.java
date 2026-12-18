package com.brick.project.health;

import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.context.event.EventListener;
import org.springframework.stereotype.Component;

@Slf4j
@Component
@RequiredArgsConstructor
public class ProjectHealthEventListener {

    private static final long DEBOUNCE_WINDOW_MS = 5_000L;

    private final ProjectHealthService projectHealthService;
    private final ConcurrentHashMap<UUID, Long> lastRecalcTimestampByProject = new ConcurrentHashMap<>();

    @EventListener
    public void onProjectHealthRecalc(ProjectHealthRecalcEvent event) {
        if (event == null || event.projectId() == null) return;
        long now = System.currentTimeMillis();
        Long previous = lastRecalcTimestampByProject.get(event.projectId());
        if (previous != null && (now - previous) < DEBOUNCE_WINDOW_MS) {
            log.debug("Debounced health recalculation for project {} (reason={})", event.projectId(), event.reason());
            return;
        }
        lastRecalcTimestampByProject.put(event.projectId(), now);
        try {
            projectHealthService.recalculateInternal(event.projectId(), event.reason());
        } catch (Exception ex) {
            log.warn("Failed to recalculate health for project {}: {}", event.projectId(), ex.getMessage());
        }
    }
}

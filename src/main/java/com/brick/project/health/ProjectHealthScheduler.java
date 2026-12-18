package com.brick.project.health;

import com.brick.project.entity.Project;
import com.brick.project.entity.ProjectStatus;
import com.brick.project.repository.ProjectRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

import java.util.List;

@Slf4j
@Component
@RequiredArgsConstructor
public class ProjectHealthScheduler {

    private final ProjectRepository projectRepository;
    private final ProjectHealthService projectHealthService;

    @Scheduled(fixedDelayString = "${brick.health.recalc-interval-ms:900000}", initialDelayString = "${brick.health.initial-delay-ms:60000}")
    public void scheduledRecalculation() {
        recalculateActiveProjects("Scheduled periodic health check");
    }

    @Scheduled(cron = "${brick.health.daily-cron:0 5 0 * * *}")
    public void dailyOverdueCheck() {
        recalculateActiveProjects("Daily date-rollover overdue check");
    }

    public int recalculateActiveProjects(String reason) {
        List<Project> active = projectRepository.findAll().stream()
                .filter(p -> p.getStatus() == ProjectStatus.ACTIVE)
                .toList();
        int updated = 0;
        for (Project p : active) {
            try {
                projectHealthService.recalculateInternal(p.getId(), reason);
                updated++;
            } catch (Exception ex) {
                log.warn("Scheduled health check failed for project {}: {}", p.getId(), ex.getMessage());
            }
        }
        return updated;
    }
}

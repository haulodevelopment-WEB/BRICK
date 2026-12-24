package com.brick.checklist.service;

import com.brick.checklist.dto.ChecklistDtos.ChecklistTemplateDto;

import java.util.List;
import java.util.Map;
import java.util.Optional;

public final class ChecklistTemplateRegistry {

    private static final List<ChecklistTemplateDto> TEMPLATES = List.of(
            ChecklistTemplateDto.builder()
                    .code("PROJECT_KICKOFF")
                    .title("Project Kickoff")
                    .description("Essential setup steps when starting a new project.")
                    .defaultRecurrence("NONE")
                    .items(List.of(
                            "Confirm project goal and success criteria",
                            "Set start date and target deadline",
                            "Outline key milestones",
                            "Capture initial scope notes",
                            "Create the first 3 actionable tasks"
                    ))
                    .build(),
            ChecklistTemplateDto.builder()
                    .code("PROJECT_HANDOVER")
                    .title("Project Handover")
                    .description("Close-out steps before delivering or wrapping up a project.")
                    .defaultRecurrence("NONE")
                    .items(List.of(
                            "Review and close remaining open tasks",
                            "Verify final deliverables and links",
                            "Update project summary documentation",
                            "Record final notes or lessons learned",
                            "Archive completed routines"
                    ))
                    .build(),
            ChecklistTemplateDto.builder()
                    .code("WEEKLY_REVIEW")
                    .title("Weekly Review")
                    .description("Reset focus every Monday with a quick solo review.")
                    .defaultRecurrence("WEEKLY")
                    .items(List.of(
                            "Clear inbox reminders and overdue items",
                            "Review tasks sitting In review",
                            "Check project health and upcoming deadlines",
                            "Review time logged across projects",
                            "Pick top priorities for NOW this week"
                    ))
                    .build(),
            ChecklistTemplateDto.builder()
                    .code("DAILY_START")
                    .title("Daily Start")
                    .description("Short morning routine to pick focus before deep work.")
                    .defaultRecurrence("DAILY")
                    .items(List.of(
                            "Check today's meetings and deadlines",
                            "Review blocked or overdue tasks",
                            "Pick top 3 focus tasks for NOW",
                            "Clear quick follow-ups"
                    ))
                    .build()
    );

    private static final Map<String, ChecklistTemplateDto> BY_CODE = Map.of(
            "PROJECT_KICKOFF", TEMPLATES.get(0),
            "PROJECT_HANDOVER", TEMPLATES.get(1),
            "WEEKLY_REVIEW", TEMPLATES.get(2),
            "DAILY_START", TEMPLATES.get(3)
    );

    private ChecklistTemplateRegistry() {}

    public static List<ChecklistTemplateDto> listAll() {
        return TEMPLATES;
    }

    public static Optional<ChecklistTemplateDto> findByCode(String code) {
        if (code == null || code.isBlank()) return Optional.empty();
        return Optional.ofNullable(BY_CODE.get(code.trim().toUpperCase()));
    }
}

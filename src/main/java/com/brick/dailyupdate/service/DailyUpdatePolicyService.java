package com.brick.dailyupdate.service;

import com.brick.attendance.entity.AttendanceRecord;
import com.brick.attendance.entity.AttendanceStatus;
import com.brick.attendance.repository.AttendanceRecordRepository;
import com.brick.common.exception.BadRequestException;
import com.brick.common.exception.ForbiddenException;
import com.brick.dailyupdate.dto.DailyUpdateWorkflowDto.DailyUpdatePolicyDto;
import com.brick.dailyupdate.entity.DailyUpdatePolicy;
import com.brick.dailyupdate.repository.DailyUpdatePolicyRepository;
import com.brick.organization.entity.Organization;
import com.brick.project.entity.Project;
import com.brick.project.repository.ProjectRepository;
import com.brick.security.OrganizationAccessService.AccessContext;
import com.brick.user.entity.User;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.*;
import java.time.format.DateTimeFormatter;
import java.util.*;

@Service
@RequiredArgsConstructor
public class DailyUpdatePolicyService {

    private final DailyUpdatePolicyRepository policyRepository;
    private final ProjectRepository projectRepository;
    private final AttendanceRecordRepository attendanceRecordRepository;
    private final DailyUpdatePermissionService permissionService;

    @Transactional(readOnly = true)
    public DailyUpdatePolicy resolveEffectivePolicy(Organization org, UUID projectId) {
        if (projectId != null) {
            Optional<DailyUpdatePolicy> projOpt = policyRepository.findByOrganizationIdAndProjectId(org.getId(), projectId);
            if (projOpt.isPresent()) {
                return projOpt.get();
            }
        }
        return policyRepository.findByOrganizationIdAndProjectIdIsNull(org.getId())
                .orElseGet(() -> DailyUpdatePolicy.builder()
                        .id(null)
                        .organization(org)
                        .reportingFrequency("DAILY")
                        .workingDays("MON,TUE,WED,THU,FRI")
                        .submissionDeadlineTime("17:30")
                        .reminderTime("16:30")
                        .lateThresholdTime("17:31")
                        .escalationTime("10:00")
                        .allowEditAfterSubmit(true)
                        .requireApproval(false)
                        .requireTomorrowPlan(false)
                        .requireCompletedOrProgress(true)
                        .build());
    }

    @Transactional(readOnly = true)
    public DailyUpdatePolicyDto getPolicyDto(AccessContext ctx, UUID projectId) {
        DailyUpdatePolicy policy = resolveEffectivePolicy(ctx.organization(), projectId);
        return toDto(policy, permissionService.canConfigurePolicy(ctx));
    }

    @Transactional
    public DailyUpdatePolicyDto updatePolicy(AccessContext ctx, DailyUpdatePolicyDto req) {
        if (!permissionService.canConfigurePolicy(ctx)) {
            throw new ForbiddenException("Only Organization Owners and Admins can configure Daily Update policies");
        }

        UUID projectId = req.getProjectId();
        Project project = null;
        DailyUpdatePolicy policy;
        if (projectId != null) {
            project = projectRepository.findByIdAndOrganizationId(projectId, ctx.organization().getId())
                    .orElseThrow(() -> new BadRequestException("Project not found in organization"));
            policy = policyRepository.findByOrganizationIdAndProjectId(ctx.organization().getId(), projectId)
                    .orElseGet(() -> DailyUpdatePolicy.builder()
                            .id(UUID.randomUUID())
                            .organization(ctx.organization())
                            .project(null)
                            .build());
            policy.setProject(project);
        } else {
            policy = policyRepository.findByOrganizationIdAndProjectIdIsNull(ctx.organization().getId())
                    .orElseGet(() -> DailyUpdatePolicy.builder()
                            .id(UUID.randomUUID())
                            .organization(ctx.organization())
                            .build());
        }

        if (req.getReportingFrequency() != null && !req.getReportingFrequency().isBlank()) {
            policy.setReportingFrequency(req.getReportingFrequency().trim().toUpperCase(Locale.ROOT));
        }
        if (req.getWorkingDays() != null && !req.getWorkingDays().isBlank()) {
            policy.setWorkingDays(req.getWorkingDays().trim().toUpperCase(Locale.ROOT));
        }
        if (isValidHhMm(req.getSubmissionDeadlineTime())) {
            policy.setSubmissionDeadlineTime(req.getSubmissionDeadlineTime().trim());
        }
        if (isValidHhMm(req.getReminderTime())) {
            policy.setReminderTime(req.getReminderTime().trim());
        }
        if (isValidHhMm(req.getLateThresholdTime())) {
            policy.setLateThresholdTime(req.getLateThresholdTime().trim());
        }
        if (isValidHhMm(req.getEscalationTime())) {
            policy.setEscalationTime(req.getEscalationTime().trim());
        }
        if (req.getAllowEditAfterSubmit() != null) {
            policy.setAllowEditAfterSubmit(req.getAllowEditAfterSubmit());
        }
        if (req.getRequireApproval() != null) {
            policy.setRequireApproval(req.getRequireApproval());
        }
        if (req.getRequireTomorrowPlan() != null) {
            policy.setRequireTomorrowPlan(req.getRequireTomorrowPlan());
        }
        if (req.getRequireCompletedOrProgress() != null) {
            policy.setRequireCompletedOrProgress(req.getRequireCompletedOrProgress());
        }

        DailyUpdatePolicy saved = policyRepository.save(policy);
        return toDto(saved, true);
    }

    public boolean isWorkingDay(DailyUpdatePolicy policy, LocalDate date) {
        if (date == null) return true;
        String workingDays = policy != null && policy.getWorkingDays() != null ? policy.getWorkingDays() : "MON,TUE,WED,THU,FRI";
        Set<String> allowed = Arrays.stream(workingDays.split(","))
                .map(s -> s.trim().toUpperCase(Locale.ROOT))
                .filter(s -> !s.isBlank())
                .collect(java.util.stream.Collectors.toSet());
        if (allowed.isEmpty()) return true;
        String dow3 = date.getDayOfWeek().name().substring(0, 3).toUpperCase(Locale.ROOT);
        return allowed.contains(dow3);
    }

    @Transactional(readOnly = true)
    public boolean isUserOnLeave(Organization org, User user, LocalDate date) {
        if (org == null || user == null || date == null) return false;
        Optional<AttendanceRecord> recOpt = attendanceRecordRepository
                .findByOrganizationIdAndEmployeeIdAndAttendanceDate(org.getId(), user.getId(), date);
        return recOpt.isPresent() && recOpt.get().getStatus() == AttendanceStatus.ON_LEAVE;
    }

    public boolean isSubmissionLate(DailyUpdatePolicy policy, LocalDate reportDate, Instant submissionTime, ZoneId zone) {
        if (reportDate == null || submissionTime == null) return false;
        ZoneId z = zone != null ? zone : ZoneId.systemDefault();
        ZonedDateTime submittedZdt = submissionTime.atZone(z);
        LocalDate submittedDate = submittedZdt.toLocalDate();
        if (submittedDate.isAfter(reportDate)) {
            return true;
        }
        if (submittedDate.isBefore(reportDate)) {
            return false;
        }
        LocalTime cutoff = parseTimeOrDefault(policy != null ? policy.getLateThresholdTime() : "17:31", LocalTime.of(17, 31));
        return !submittedZdt.toLocalTime().isBefore(cutoff);
    }

    public boolean isReminderDueNow(DailyUpdatePolicy policy, LocalDate today, ZoneId zone) {
        if (!isWorkingDay(policy, today)) return false;
        ZoneId z = zone != null ? zone : ZoneId.systemDefault();
        LocalTime reminderAt = parseTimeOrDefault(policy != null ? policy.getReminderTime() : "16:30", LocalTime.of(16, 30));
        return !LocalTime.now(z).isBefore(reminderAt);
    }

    public DailyUpdatePolicyDto toDto(DailyUpdatePolicy policy, boolean canEditPolicy) {
        return DailyUpdatePolicyDto.builder()
                .id(policy.getId())
                .projectId(policy.getProject() != null ? policy.getProject().getId() : null)
                .reportingFrequency(policy.getReportingFrequency())
                .workingDays(policy.getWorkingDays())
                .submissionDeadlineTime(policy.getSubmissionDeadlineTime())
                .reminderTime(policy.getReminderTime())
                .lateThresholdTime(policy.getLateThresholdTime())
                .escalationTime(policy.getEscalationTime())
                .allowEditAfterSubmit(policy.isAllowEditAfterSubmit())
                .requireApproval(policy.isRequireApproval())
                .requireTomorrowPlan(policy.isRequireTomorrowPlan())
                .requireCompletedOrProgress(policy.isRequireCompletedOrProgress())
                .canEditPolicy(canEditPolicy)
                .build();
    }

    private boolean isValidHhMm(String raw) {
        if (raw == null || raw.isBlank()) return false;
        try {
            LocalTime.parse(raw.trim(), DateTimeFormatter.ofPattern("H:mm"));
            return true;
        } catch (Exception ex) {
            return false;
        }
    }

    private LocalTime parseTimeOrDefault(String raw, LocalTime fallback) {
        if (raw == null || raw.isBlank()) return fallback;
        try {
            return LocalTime.parse(raw.trim(), DateTimeFormatter.ofPattern("H:mm"));
        } catch (Exception ex) {
            return fallback;
        }
    }
}

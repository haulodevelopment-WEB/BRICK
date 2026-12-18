package com.brick.meeting.service;

import com.brick.common.exception.BadRequestException;
import com.brick.common.exception.ForbiddenException;
import com.brick.common.exception.ResourceNotFoundException;
import com.brick.department.entity.DepartmentMember;
import com.brick.department.repository.DepartmentMemberRepository;
import com.brick.employee.entity.Department;
import com.brick.employee.entity.Employee;
import com.brick.employee.repository.DepartmentRepository;
import com.brick.employee.repository.EmployeeRepository;
import com.brick.meeting.dto.EmployeeMentionSearchDto;
import com.brick.meeting.dto.MeetingInviteOptionsDto;
import com.brick.meeting.dto.MeetingInviteOptionsDto.GroupOptionDto;
import com.brick.meeting.entity.Meeting;
import com.brick.meeting.entity.MeetingAttachment;
import com.brick.meeting.entity.MeetingComment;
import com.brick.meeting.entity.MeetingParticipant;
import com.brick.meeting.enums.MeetingAttachmentVisibility;
import com.brick.meeting.enums.MeetingCommentType;
import com.brick.meeting.enums.ParticipantResponseStatus;
import com.brick.meeting.repository.MeetingCommentRecipientRepository;
import com.brick.meeting.repository.MeetingMentionRepository;
import com.brick.meeting.repository.MeetingParticipantRepository;
import com.brick.meeting.repository.MeetingRepository;
import com.brick.organization.entity.MembershipRole;
import com.brick.organization.entity.MembershipStatus;
import com.brick.organization.entity.OrganizationMembership;
import com.brick.organization.repository.OrganizationMembershipRepository;
import com.brick.security.OrganizationAccessService.AccessContext;
import com.brick.team.entity.Team;
import com.brick.team.entity.TeamMember;
import com.brick.team.repository.TeamMemberRepository;
import com.brick.team.repository.TeamRepository;
import com.brick.user.entity.User;
import com.brick.user.entity.UserStatus;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.*;

@Service
@RequiredArgsConstructor
public class MeetingPermissionService {

    private static final Set<String> INACTIVE_EMP_STATUSES = Set.of("SUSPENDED", "DEACTIVATED");

    private final MeetingRepository meetingRepository;
    private final MeetingParticipantRepository participantRepository;
    private final MeetingMentionRepository mentionRepository;
    private final MeetingCommentRecipientRepository commentRecipientRepository;
    private final OrganizationMembershipRepository membershipRepository;
    private final EmployeeRepository employeeRepository;
    private final TeamRepository teamRepository;
    private final TeamMemberRepository teamMemberRepository;
    private final DepartmentRepository departmentRepository;
    private final DepartmentMemberRepository departmentMemberRepository;

    public Meeting requireOrgMeeting(UUID meetingId, UUID orgId) {
        return meetingRepository.findByIdAndOrganizationId(meetingId, orgId)
                .orElseThrow(() -> new ResourceNotFoundException("Meeting not found: " + meetingId));
    }

    public boolean isAdmin(AccessContext ctx) {
        return ctx.role() == MembershipRole.OWNER || ctx.role() == MembershipRole.ADMIN;
    }

    public boolean isOrganizer(Meeting meeting, UUID userId) {
        return meeting != null && meeting.getOrganizer() != null
                && Objects.equals(meeting.getOrganizer().getId(), userId);
    }

    public boolean isActiveParticipant(UUID meetingId, UUID userId) {
        return participantRepository.findActiveByMeetingIdAndUserId(meetingId, userId).isPresent();
    }

    public boolean canViewMeeting(AccessContext ctx, Meeting meeting) {
        if (meeting == null || !Objects.equals(meeting.getOrganization().getId(), ctx.organization().getId())) {
            return false;
        }
        UUID userId = ctx.user().getId();
        if (isOrganizer(meeting, userId)) {
            return true;
        }
        if (meeting.isPersonal()) {
            return isActiveParticipant(meeting.getId(), userId);
        }
        if (isAdmin(ctx) || isActiveParticipant(meeting.getId(), userId)) {
            return true;
        }
        return mentionRepository.findByMeetingIdOrderByCreatedAtAsc(meeting.getId()).stream()
                .anyMatch(mm -> Objects.equals(mm.getMentionedUser().getId(), userId));
    }

    public void requireCanViewMeeting(AccessContext ctx, Meeting meeting) {
        if (!canViewMeeting(ctx, meeting)) {
            throw new ForbiddenException("You do not have permission to view this meeting.");
        }
    }

    public boolean canEditMeeting(AccessContext ctx, Meeting meeting) {
        if (meeting == null || !Objects.equals(meeting.getOrganization().getId(), ctx.organization().getId())) {
            return false;
        }
        if (meeting.isPersonal()) {
            return isOrganizer(meeting, ctx.user().getId());
        }
        return isOrganizer(meeting, ctx.user().getId()) || isAdmin(ctx);
    }

    public void requireCanEditMeeting(AccessContext ctx, Meeting meeting) {
        if (!canEditMeeting(ctx, meeting)) {
            throw new ForbiddenException("Only the meeting organizer or an organization administrator can modify this meeting.");
        }
    }

    public boolean canManageParticipants(AccessContext ctx, Meeting meeting) {
        return canEditMeeting(ctx, meeting);
    }

    public void requireCanManageParticipants(AccessContext ctx, Meeting meeting) {
        if (!canManageParticipants(ctx, meeting)) {
            throw new ForbiddenException("Only the meeting organizer or an administrator can manage meeting participants.");
        }
    }

    public boolean canCommentPublic(AccessContext ctx, Meeting meeting) {
        if (meeting == null || !meeting.isAllowPublicComments()) {
            return false;
        }
        return isActiveParticipant(meeting.getId(), ctx.user().getId()) || isOrganizer(meeting, ctx.user().getId());
    }

    public boolean canCommentPrivate(AccessContext ctx, Meeting meeting) {
        if (meeting == null || !meeting.isAllowPrivateComments()) {
            return false;
        }
        return isActiveParticipant(meeting.getId(), ctx.user().getId()) || isOrganizer(meeting, ctx.user().getId());
    }

    /**
     * Strict comment visibility enforcement:
     * - PUBLIC: visible to users authorized to view the meeting (and not deleted).
     * - PRIVATE: visible ONLY to an active participant (or organizer) who is EITHER the comment author
     *   OR explicitly listed in meeting_comment_recipients. Even the meeting organizer or org admin
     *   cannot view a private comment unless explicitly selected!
     */
    public boolean canViewComment(UUID viewerUserId, Meeting meeting, MeetingComment comment, boolean isExplicitRecipient) {
        if (comment == null || comment.getDeletedAt() != null) {
            return false;
        }
        if (comment.getCommentType() == MeetingCommentType.PUBLIC) {
            return true;
        }
        boolean stillParticipant = isOrganizer(meeting, viewerUserId) || isActiveParticipant(meeting.getId(), viewerUserId);
        if (!stillParticipant) {
            return false;
        }
        return Objects.equals(comment.getAuthor().getId(), viewerUserId) || isExplicitRecipient;
    }

    public boolean canViewAttachment(AccessContext ctx, Meeting meeting, MeetingAttachment att) {
        if (att == null || !Objects.equals(att.getOrganization().getId(), ctx.organization().getId())
                || !Objects.equals(att.getMeeting().getId(), meeting.getId())) {
            return false;
        }
        if (!canViewMeeting(ctx, meeting)) {
            return false;
        }
        UUID viewerUserId = ctx.user().getId();
        if (att.getVisibility() == MeetingAttachmentVisibility.PRIVATE && att.getCommentId() != null) {
            boolean stillParticipant = isOrganizer(meeting, viewerUserId) || isActiveParticipant(meeting.getId(), viewerUserId);
            if (!stillParticipant) {
                return false;
            }
            if (Objects.equals(att.getUploadedBy().getId(), viewerUserId)) {
                return true;
            }
            return commentRecipientRepository.existsByCommentIdAndRecipientId(att.getCommentId(), viewerUserId);
        }
        return true;
    }

    public Map<UUID, User> requireActiveOrgUsers(UUID orgId, Collection<UUID> userIds) {
        if (userIds == null || userIds.isEmpty()) {
            return Collections.emptyMap();
        }
        Set<UUID> requested = new LinkedHashSet<>(userIds);
        requested.remove(null);
        if (requested.isEmpty()) {
            return Collections.emptyMap();
        }

        List<OrganizationMembership> memberships = membershipRepository.findByOrganizationIdAndStatusWithUser(orgId, MembershipStatus.ACTIVE);
        Map<UUID, User> activeByUserId = new LinkedHashMap<>();
        for (OrganizationMembership m : memberships) {
            User u = m.getUser();
            if (u != null && m.getStatus() == MembershipStatus.ACTIVE && u.getStatus() == UserStatus.ACTIVE) {
                activeByUserId.put(u.getId(), u);
            }
        }

        Map<UUID, Employee> empByUserId = new HashMap<>();
        for (Employee emp : employeeRepository.findByOrganizationIdOrderBySortOrderAscCreatedAtAsc(orgId)) {
            if (emp.getUser() != null) {
                empByUserId.put(emp.getUser().getId(), emp);
            }
        }

        Map<UUID, User> resolved = new LinkedHashMap<>();
        for (UUID uid : requested) {
            User u = activeByUserId.get(uid);
            if (u == null) {
                throw new BadRequestException("Selected user is not an active member of this organization: " + uid);
            }
            Employee emp = empByUserId.get(uid);
            if (emp != null && emp.getStatus() != null
                    && INACTIVE_EMP_STATUSES.contains(emp.getStatus().toUpperCase(Locale.ROOT))) {
                throw new BadRequestException("Selected employee is inactive and cannot be invited or mentioned: " + emp.getFullName());
            }
            resolved.put(uid, u);
        }
        return resolved;
    }

    @Transactional(readOnly = true)
    public Set<UUID> resolveActiveUserIdsFromGroups(
            UUID orgId, Collection<UUID> teamIds, Collection<UUID> departmentIds) {
        if ((teamIds == null || teamIds.isEmpty()) && (departmentIds == null || departmentIds.isEmpty())) {
            return Collections.emptySet();
        }
        Set<UUID> activeOrgUserIds = collectActiveOrgMemberUserIds(orgId);
        Set<UUID> resolved = new LinkedHashSet<>();

        if (teamIds != null) {
            for (UUID tid : teamIds) {
                if (tid == null) continue;
                Team team = teamRepository.findByIdAndOrganizationId(tid, orgId)
                        .orElseThrow(() -> new BadRequestException("Selected team was not found in this organization: " + tid));
                for (UUID uid : collectActiveTeamUserIds(team, activeOrgUserIds)) {
                    resolved.add(uid);
                }
            }
        }

        if (departmentIds != null) {
            for (UUID did : departmentIds) {
                if (did == null) continue;
                Department dept = departmentRepository.findByIdAndOrganizationId(did, orgId)
                        .orElseThrow(() -> new BadRequestException("Selected department was not found in this organization: " + did));
                for (UUID uid : collectActiveDepartmentUserIds(orgId, dept, activeOrgUserIds)) {
                    resolved.add(uid);
                }
            }
        }
        return resolved;
    }

    @Transactional(readOnly = true)
    public MeetingInviteOptionsDto getInviteOptions(UUID orgId) {
        Set<UUID> activeUserIds = collectActiveOrgMemberUserIds(orgId);
        List<Employee> allEmployees = employeeRepository.findByOrganizationIdOrderBySortOrderAscCreatedAtAsc(orgId);
        List<EmployeeMentionSearchDto> empDtos = new ArrayList<>();
        for (Employee emp : allEmployees) {
            if (emp.getUser() == null || !activeUserIds.contains(emp.getUser().getId())) continue;
            empDtos.add(EmployeeMentionSearchDto.builder()
                    .userId(emp.getUser().getId())
                    .employeeId(emp.getId())
                    .fullName(emp.getFullName())
                    .initials(emp.getInitials())
                    .avatarUrl(emp.getAvatarUrl())
                    .jobTitle(emp.getJobTitle())
                    .departmentName(emp.getDepartmentName())
                    .email(emp.getEmail())
                    .active(true)
                    .build());
        }

        List<GroupOptionDto> teamDtos = new ArrayList<>();
        for (Team t : teamRepository.findByOrganizationIdOrderByCreatedAtDesc(orgId)) {
            if (t.getStatus() != null && !"ACTIVE".equalsIgnoreCase(t.getStatus())) continue;
            List<UUID> memberUserIds = new ArrayList<>(collectActiveTeamUserIds(t, activeUserIds));
            teamDtos.add(GroupOptionDto.builder()
                    .id(t.getId())
                    .name(t.getName())
                    .code(t.getCode())
                    .subtitle(t.getDepartment() != null ? t.getDepartment().getName() : t.getCategory())
                    .memberCount(memberUserIds.size())
                    .memberUserIds(memberUserIds)
                    .build());
        }

        List<GroupOptionDto> deptDtos = new ArrayList<>();
        for (Department d : departmentRepository.findByOrganizationIdOrderBySortOrderAsc(orgId)) {
            List<UUID> memberUserIds = new ArrayList<>(collectActiveDepartmentUserIds(orgId, d, activeUserIds));
            deptDtos.add(GroupOptionDto.builder()
                    .id(d.getId())
                    .name(d.getName())
                    .code(d.getDepartmentCode())
                    .subtitle(d.getSubtitle())
                    .memberCount(memberUserIds.size())
                    .memberUserIds(memberUserIds)
                    .build());
        }

        return MeetingInviteOptionsDto.builder()
                .employees(empDtos)
                .teams(teamDtos)
                .departments(deptDtos)
                .build();
    }

    private Set<UUID> collectActiveOrgMemberUserIds(UUID orgId) {
        Set<UUID> validUserIds = new LinkedHashSet<>();
        for (OrganizationMembership m : membershipRepository.findByOrganizationIdAndStatusWithUser(orgId, MembershipStatus.ACTIVE)) {
            if (m.getUser() != null && m.getUser().getStatus() == UserStatus.ACTIVE) {
                validUserIds.add(m.getUser().getId());
            }
        }
        Set<UUID> inactiveEmpUserIds = new HashSet<>();
        for (Employee emp : employeeRepository.findByOrganizationIdOrderBySortOrderAscCreatedAtAsc(orgId)) {
            if (emp.getUser() != null && emp.getStatus() != null
                    && INACTIVE_EMP_STATUSES.contains(emp.getStatus().toUpperCase(Locale.ROOT))) {
                inactiveEmpUserIds.add(emp.getUser().getId());
            }
        }
        validUserIds.removeAll(inactiveEmpUserIds);
        return validUserIds;
    }

    private Set<UUID> collectActiveTeamUserIds(Team team, Set<UUID> activeOrgUserIds) {
        Set<UUID> out = new LinkedHashSet<>();
        for (TeamMember tm : teamMemberRepository.findByTeamIdWithEmployee(team.getId())) {
            addActiveEmployeeUser(tm.getEmployee(), activeOrgUserIds, out);
        }
        addActiveEmployeeUser(team.getTeamLead(), activeOrgUserIds, out);
        addActiveEmployeeUser(team.getAssistantTeamLead(), activeOrgUserIds, out);
        addActiveEmployeeUser(team.getReportingManager(), activeOrgUserIds, out);
        return out;
    }

    private Set<UUID> collectActiveDepartmentUserIds(UUID orgId, Department dept, Set<UUID> activeOrgUserIds) {
        Set<UUID> out = new LinkedHashSet<>();
        for (DepartmentMember dm : departmentMemberRepository.findByDepartmentIdAndStatusWithEmployee(dept.getId(), "ACTIVE")) {
            addActiveEmployeeUser(dm.getEmployee(), activeOrgUserIds, out);
        }
        for (Employee emp : employeeRepository.findByOrganizationIdAndDepartmentIdOrderBySortOrderAsc(orgId, dept.getId())) {
            addActiveEmployeeUser(emp, activeOrgUserIds, out);
        }
        if (dept.getDepartmentHead() != null && activeOrgUserIds.contains(dept.getDepartmentHead().getId())) {
            out.add(dept.getDepartmentHead().getId());
        }
        addActiveEmployeeUser(dept.getHeadEmployee(), activeOrgUserIds, out);
        addActiveEmployeeUser(dept.getAssistantDepartmentHead(), activeOrgUserIds, out);
        addActiveEmployeeUser(dept.getReportingManager(), activeOrgUserIds, out);
        return out;
    }

    private void addActiveEmployeeUser(Employee emp, Set<UUID> activeOrgUserIds, Set<UUID> out) {
        if (emp != null && emp.getUser() != null && activeOrgUserIds.contains(emp.getUser().getId())) {
            out.add(emp.getUser().getId());
        }
    }

    public MeetingParticipant requireActiveParticipant(UUID meetingId, UUID userId) {
        MeetingParticipant p = participantRepository.findActiveByMeetingIdAndUserId(meetingId, userId)
                .orElseThrow(() -> new ForbiddenException("Only active invited participants can perform this action."));
        if (p.getResponseStatus() == ParticipantResponseStatus.REMOVED || p.getRemovedAt() != null) {
            throw new ForbiddenException("Your invitation to this meeting was removed.");
        }
        return p;
    }
}

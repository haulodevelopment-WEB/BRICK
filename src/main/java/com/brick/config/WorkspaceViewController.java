package com.brick.config;

import jakarta.servlet.http.HttpServletRequest;
import org.springframework.stereotype.Controller;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;

/**
 * Clean workspace URL forwards for the Department and Team Management pages
 * while preserving static /pages/** paths across the application.
 */
@Controller
public class WorkspaceViewController {

    @GetMapping({"/workspace", "/workspace/"})
    public String workspaceOverview() {
        return "forward:/pages/workspace/workspace.html";
    }

    @GetMapping({"/workspace/organization", "/workspace/organization/"})
    public String organizationData() {
        return "forward:/pages/workspace/organization/organization.html";
    }

    @GetMapping({"/workspace/departments", "/workspace/departments/"})
    public String departmentsListing() {
        return "forward:/pages/workspace/departments/departments-page/departments.html";
    }

    @GetMapping("/workspace/departments/{departmentId}")
    public String departmentDetails(@PathVariable("departmentId") String departmentId) {
        return "forward:/pages/workspace/departments/department-details/department-details.html";
    }

    @GetMapping({"/workspace/teams", "/workspace/teams/"})
    public String teamsListing() {
        return "forward:/pages/workspace/teams/teams-page/teams.html";
    }

    @GetMapping("/workspace/teams/{teamId}")
    public String teamDetails(@PathVariable("teamId") String teamId) {
        return "forward:/pages/workspace/teams/team-details/team-details.html";
    }

    @GetMapping({"/workspace/employees", "/workspace/employees/"})
    public String employeesDirectory() {
        return "forward:/pages/workspace/employees/employees.html";
    }

    @GetMapping("/workspace/employees/{employeeId}")
    public String employeeDetails(@PathVariable("employeeId") String employeeId) {
        return "forward:/pages/workspace/employees/employee-details.html";
    }

    @GetMapping({"/workspace/roles", "/workspace/roles/", "/workspace/roles-permissions", "/workspace/roles-permissions/"})
    public String rolesPermissions() {
        return "forward:/pages/workspace/roles-permissions/roles-permissions.html";
    }

    @GetMapping({"/workspace/onboarding", "/workspace/onboarding/", "/workspace/invitations", "/workspace/invitations/", "/workspace/employee-invitations", "/workspace/employee-invitations/"})
    public String employeeInvitations() {
        return "forward:/pages/workspace/employees/tabs/employee-invitations/invitations.html";
    }

    @GetMapping("/pages/login/login.html")
    public String redirectLegacyLogin(HttpServletRequest request) {
        return buildRedirect("/pages/login-register/login/login.html", request);
    }

    @GetMapping("/pages/register/register.html")
    public String redirectLegacyRegister(HttpServletRequest request) {
        return buildRedirect("/pages/login-register/register/register.html", request);
    }

    private String buildRedirect(String basePath, HttpServletRequest request) {
        String query = request.getQueryString();
        return "redirect:" + (query != null && !query.isBlank() ? basePath + "?" + query : basePath);
    }

    @GetMapping({"/terms", "/terms/", "/terms-of-service", "/terms-of-service/"})
    public String termsOfService() {
        return "forward:/pages/legal/terms.html";
    }

    @GetMapping({"/privacy", "/privacy/", "/privacy-policy", "/privacy-policy/"})
    public String privacyPolicy() {
        return "forward:/pages/legal/privacy.html";
    }

    @GetMapping({"/profile", "/profile/", "/my-profile", "/my-profile/"})
    public String myProfile() {
        return "forward:/pages/profile-page/profile.html";
    }

    @GetMapping({"/profile/share", "/share-profile"})
    public String shareProfileStudio() {
        return "forward:/pages/profile-page/share-profile/share-profile.html";
    }

    @GetMapping("/shared/profile/{token}")
    public String publicSharedProfileViewer(@PathVariable("token") String token) {
        return "forward:/pages/profile-page/share-profile/shared-profile-viewer.html";
    }

    @GetMapping("/pages/profile/profile.html")
    public String redirectLegacyProfile(HttpServletRequest request) {
        return buildRedirect("/pages/profile-page/profile.html", request);
    }

    @GetMapping("/pages/profile/share-profile/share-profile.html")
    public String redirectLegacyShareProfile(HttpServletRequest request) {
        return buildRedirect("/pages/profile-page/share-profile/share-profile.html", request);
    }

    @GetMapping("/pages/profile/share-profile/shared-profile-viewer.html")
    public String redirectLegacySharedProfileViewer(HttpServletRequest request) {
        return buildRedirect("/pages/profile-page/share-profile/shared-profile-viewer.html", request);
    }

    @GetMapping("/pages/calendar/calendar.html")
    public String redirectLegacyCalendar(HttpServletRequest request) {
        return buildRedirect("/pages/calendar/calendar-page/calendar.html", request);
    }

    @GetMapping({"/pages/departments/departments.html", "/pages/departments/departments-page/departments.html"})
    public String redirectLegacyDepartments(HttpServletRequest request) {
        return buildRedirect("/pages/workspace/departments/departments-page/departments.html", request);
    }

    @GetMapping({"/pages/departments/department-details.html", "/pages/departments/department-details/department-details.html"})
    public String redirectLegacyDepartmentDetails(HttpServletRequest request) {
        return buildRedirect("/pages/workspace/departments/department-details/department-details.html", request);
    }

    @GetMapping({"/pages/teams/teams.html", "/pages/teams/teams-page/teams.html"})
    public String redirectLegacyTeams(HttpServletRequest request) {
        return buildRedirect("/pages/workspace/teams/teams-page/teams.html", request);
    }

    @GetMapping({"/pages/teams/team-details.html", "/pages/teams/team-details/team-details.html"})
    public String redirectLegacyTeamDetails(HttpServletRequest request) {
        return buildRedirect("/pages/workspace/teams/team-details/team-details.html", request);
    }
}

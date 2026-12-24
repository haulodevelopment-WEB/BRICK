package com.brick.security;

import com.brick.common.exception.ForbiddenException;
import com.brick.organization.entity.Organization;
import com.brick.organization.repository.OrganizationRepository;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import lombok.RequiredArgsConstructor;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Component;
import org.springframework.web.servlet.HandlerInterceptor;

import java.util.List;
import java.util.regex.Pattern;

/**
 * Enforces PERSONAL workspace restrictions before @RequestBody / @Valid runs
 * so restricted endpoints always return 403 Forbidden rather than 400 validation errors.
 *
 * The organization account_type database lookup executes ONLY when the request matches
 * RESTRICTED_ROUTES; unrelated requests return immediately with zero database queries.
 */
@Component
@RequiredArgsConstructor
public class PersonalWorkspaceGuardInterceptor implements HandlerInterceptor {

    private record RestrictedRoute(String method, String pathPrefix, boolean exact, Pattern regex) {
        RestrictedRoute(String method, String pathPrefix, boolean exact) {
            this(method, pathPrefix, exact, null);
        }

        static RestrictedRoute pattern(String method, String regex) {
            return new RestrictedRoute(method, null, false, Pattern.compile(regex));
        }

        boolean matches(String reqMethod, String reqPath) {
            if (method != null && !method.equalsIgnoreCase(reqMethod)) {
                return false;
            }
            if (regex != null) {
                return regex.matcher(reqPath).matches();
            }
            if (exact) {
                return pathPrefix.equals(reqPath);
            }
            return reqPath.equals(pathPrefix) || reqPath.startsWith(pathPrefix + "/");
        }
    }

    /**
     * Single explicit list of routes and HTTP methods restricted for PERSONAL workspaces.
     * Any request not matching this list returns immediately without a database lookup.
     */
    private static final List<RestrictedRoute> RESTRICTED_ROUTES = List.of(
            // Workspace / employee directory & structure
            new RestrictedRoute("GET", "/api/employees/onboarding", true),
            new RestrictedRoute("GET", "/api/employees/structure", true),
            new RestrictedRoute("GET", "/api/workspace/organization-directory", true),
            new RestrictedRoute("GET", "/api/workspace/organization-hierarchy", true),

            // Employee, department, team mutations
            new RestrictedRoute("POST", "/api/employees", false),
            new RestrictedRoute("PUT", "/api/employees", false),
            new RestrictedRoute("PATCH", "/api/employees", false),
            new RestrictedRoute("DELETE", "/api/employees", false),
            new RestrictedRoute("POST", "/api/departments", false),
            new RestrictedRoute("PUT", "/api/departments", false),
            new RestrictedRoute("PATCH", "/api/departments", false),
            new RestrictedRoute("DELETE", "/api/departments", false),
            new RestrictedRoute("POST", "/api/teams", false),
            new RestrictedRoute("PUT", "/api/teams", false),
            new RestrictedRoute("PATCH", "/api/teams", false),
            new RestrictedRoute("DELETE", "/api/teams", false),

            // Project access grants, team assignment/transfer, members, lead
            new RestrictedRoute("GET", "/api/projects/unassigned", true),
            RestrictedRoute.pattern("GET", "^/api/projects/[^/]+/access$"),
            RestrictedRoute.pattern("GET", "^/api/projects/[^/]+/team-transfer-preview$"),
            RestrictedRoute.pattern("PUT", "^/api/projects/[^/]+/team$"),
            RestrictedRoute.pattern("POST", "^/api/projects/[^/]+/access-grants$"),
            RestrictedRoute.pattern("DELETE", "^/api/projects/[^/]+/access-grants/[^/]+$"),
            RestrictedRoute.pattern("GET", "^/api/projects/[^/]+/members$"),
            RestrictedRoute.pattern("POST", "^/api/projects/[^/]+/members$"),
            RestrictedRoute.pattern("DELETE", "^/api/projects/[^/]+/members/[^/]+$"),
            RestrictedRoute.pattern("PATCH", "^/api/projects/[^/]+/assign$"),
            RestrictedRoute.pattern("PATCH", "^/api/projects/[^/]+/lead$"),
            RestrictedRoute.pattern("GET", "^/api/projects/[^/]+/teams$"),
            RestrictedRoute.pattern("PUT", "^/api/projects/[^/]+/teams$"),

            // Roles, access levels, permission catalog, user access & overrides
            new RestrictedRoute(null, "/api/access-levels", false),
            new RestrictedRoute(null, "/api/roles", false),
            new RestrictedRoute(null, "/api/org-roles", false),
            new RestrictedRoute("GET", "/api/permissions", false),
            RestrictedRoute.pattern("GET", "^/api/users/[^/]+/access$"),
            RestrictedRoute.pattern("PUT", "^/api/users/[^/]+/access$"),
            RestrictedRoute.pattern("PUT", "^/api/users/[^/]+/role$"),
            RestrictedRoute.pattern("GET", "^/api/users/[^/]+/effective-permissions$"),
            RestrictedRoute.pattern("POST", "^/api/users/[^/]+/permission-overrides$"),
            RestrictedRoute.pattern("DELETE", "^/api/users/[^/]+/permission-overrides/[^/]+$"),

            // Organization settings, members, roles, overrides, scopes, ownership transfer
            new RestrictedRoute("PUT", "/api/settings/organization", true),
            new RestrictedRoute("PUT", "/api/settings/members", false),
            new RestrictedRoute("DELETE", "/api/settings/members", false),
            new RestrictedRoute("PUT", "/api/settings/roles", false),
            new RestrictedRoute("GET", "/api/settings/hierarchy-roles", false),
            new RestrictedRoute("PUT", "/api/settings/hierarchy-roles", false),
            new RestrictedRoute("POST", "/api/settings/overrides", false),
            new RestrictedRoute("DELETE", "/api/settings/overrides", false),
            new RestrictedRoute("POST", "/api/settings/manager-scopes", false),
            new RestrictedRoute("DELETE", "/api/settings/manager-scopes", false),
            new RestrictedRoute("POST", "/api/settings/organization/transfer-ownership", true),

            // Timesheet approval & Role Views context (organization-only)
            RestrictedRoute.pattern("POST", "^/api/me/overview/timesheets/[^/]+/approve$"),
            new RestrictedRoute("GET", "/api/me/role-context", false)
    );

    private final OrganizationRepository organizationRepository;

    @Override
    public boolean preHandle(HttpServletRequest request, HttpServletResponse response, Object handler) {
        String path = request.getRequestURI();
        String method = request.getMethod();
        if (!isRestrictedPath(method, path)) {
            return true;
        }

        Authentication auth = SecurityContextHolder.getContext().getAuthentication();
        if (auth == null || !(auth.getPrincipal() instanceof CustomUserDetails cud) || cud.getActiveOrganizationId() == null) {
            return true;
        }

        Organization org = organizationRepository.findById(cud.getActiveOrganizationId()).orElse(null);
        if (org != null && "PERSONAL".equalsIgnoreCase(org.getAccountType())) {
            throw new ForbiddenException(
                    "This feature is not available for personal workspaces. Create an organization workspace to use this feature.");
        }
        return true;
    }

    private boolean isRestrictedPath(String method, String path) {
        for (RestrictedRoute route : RESTRICTED_ROUTES) {
            if (route.matches(method, path)) {
                return true;
            }
        }
        return false;
    }
}

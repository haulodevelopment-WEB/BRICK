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

/**
 * Enforces PERSONAL workspace restrictions before @RequestBody / @Valid runs
 * so restricted endpoints always return 403 Forbidden rather than 400 validation errors.
 */
@Component
@RequiredArgsConstructor
public class PersonalWorkspaceGuardInterceptor implements HandlerInterceptor {

    private record RestrictedRoute(String method, String pathPrefix, boolean exact) {
        boolean matches(String reqMethod, String reqPath) {
            if (method != null && !method.equalsIgnoreCase(reqMethod)) {
                return false;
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
            new RestrictedRoute("GET", "/api/employees/onboarding", true),
            new RestrictedRoute("GET", "/api/employees/structure", true),
            new RestrictedRoute("GET", "/api/workspace/organization-directory", true),
            new RestrictedRoute("GET", "/api/workspace/organization-hierarchy", true),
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
            new RestrictedRoute("POST", "/api/roles", false),
            new RestrictedRoute("PUT", "/api/roles", false),
            new RestrictedRoute("PATCH", "/api/roles", false),
            new RestrictedRoute("DELETE", "/api/roles", false),
            new RestrictedRoute("POST", "/api/settings/overrides", false),
            new RestrictedRoute("DELETE", "/api/settings/overrides", false),
            new RestrictedRoute("POST", "/api/settings/manager-scopes", false),
            new RestrictedRoute("DELETE", "/api/settings/manager-scopes", false),
            new RestrictedRoute("POST", "/api/settings/organization/transfer-ownership", true)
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

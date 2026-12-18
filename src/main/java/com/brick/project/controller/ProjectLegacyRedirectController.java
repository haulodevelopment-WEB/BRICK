package com.brick.project.controller;

import jakarta.servlet.http.HttpServletRequest;
import org.springframework.stereotype.Controller;
import org.springframework.web.bind.annotation.GetMapping;

/**
 * Preserves backward compatibility for historical links pointing to
 * /pages/projects/project-detail/project-detail.html after moving the folder to project-tabs/.
 */
@Controller
public class ProjectLegacyRedirectController {

    @GetMapping("/pages/projects/project-detail/project-detail.html")
    public String redirectLegacyProjectDetail(HttpServletRequest request) {
        String query = request.getQueryString();
        String target = "/pages/projects/project-tabs/project-detail/project-detail.html";
        if (query != null && !query.isBlank()) {
            target += "?" + query;
        }
        return "redirect:" + target;
    }

    @GetMapping("/pages/projects/create-project/create-project.html")
    public String redirectLegacyCreateProject(HttpServletRequest request) {
        String query = request.getQueryString();
        String target = "/pages/projects/project-tabs/create-project/create-project.html";
        if (query != null && !query.isBlank()) {
            target += "?" + query;
        }
        return "redirect:" + target;
    }

    @GetMapping("/pages/daily-update/create.html")
    public String redirectLegacyDailyUpdateCreate(HttpServletRequest request) {
        String query = request.getQueryString();
        String target = "/pages/projects/project-tabs/project-daily-updates/create.html";
        if (query != null && !query.isBlank()) {
            target += "?" + query;
        }
        return "redirect:" + target;
    }
}

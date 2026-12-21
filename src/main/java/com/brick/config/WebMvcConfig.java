package com.brick.config;

import com.brick.security.PersonalWorkspaceGuardInterceptor;
import lombok.RequiredArgsConstructor;
import org.springframework.context.annotation.Configuration;
import org.springframework.core.env.Environment;
import org.springframework.core.env.Profiles;
import org.springframework.http.CacheControl;
import org.springframework.web.servlet.config.annotation.InterceptorRegistry;
import org.springframework.web.servlet.config.annotation.ResourceHandlerRegistry;
import org.springframework.web.servlet.config.annotation.ViewControllerRegistry;
import org.springframework.web.servlet.config.annotation.WebMvcConfigurer;

import java.nio.file.Paths;

@Configuration
@RequiredArgsConstructor
public class WebMvcConfig implements WebMvcConfigurer {

    private final Environment environment;
    private final PersonalWorkspaceGuardInterceptor personalWorkspaceGuardInterceptor;

    @Override
    public void addInterceptors(InterceptorRegistry registry) {
        registry.addInterceptor(personalWorkspaceGuardInterceptor)
                .addPathPatterns("/api/**");
    }

    @Override
    public void addViewControllers(ViewControllerRegistry registry) {
        if (environment.acceptsProfiles(Profiles.of("dev", "local", "test"))) {
            registry.addRedirectViewController("/management", "/management/index.html");
            registry.addRedirectViewController("/management/", "/management/index.html");
        }
    }

    @Override
    public void addResourceHandlers(ResourceHandlerRegistry registry) {
        if (environment.acceptsProfiles(Profiles.of("dev", "local"))) {
            String devUsePath = Paths.get("dev use").toAbsolutePath().toUri().toString();
            String location = devUsePath.endsWith("/") ? devUsePath : devUsePath + "/";
            registry.addResourceHandler("/dev use/**", "/dev%20use/**", "/dev-use/**", "/devuse/**")
                    .addResourceLocations(location);
        }

        if (environment.acceptsProfiles(Profiles.of("dev", "local", "test"))) {
            String managementPath = Paths.get("management", "frontend").toAbsolutePath().toUri().toString();
            String managementLoc = managementPath.endsWith("/") ? managementPath : managementPath + "/";
            registry.addResourceHandler("/management/**")
                    .addResourceLocations(managementLoc);
        }

        String avatarUploads = Paths.get("uploads", "avatars").toAbsolutePath().toUri().toString();
        registry.addResourceHandler("/uploads/avatars/**")
                .addResourceLocations(avatarUploads.endsWith("/") ? avatarUploads : avatarUploads + "/");

        String docUploads = Paths.get("uploads", "project-docs").toAbsolutePath().toUri().toString();
        registry.addResourceHandler("/uploads/project-docs/**")
                .addResourceLocations(docUploads.endsWith("/") ? docUploads : docUploads + "/");

        CacheControl noCache = CacheControl.noCache();
        registry.addResourceHandler("/shared/**")
                .addResourceLocations("classpath:/static/shared/")
                .setCacheControl(noCache);
        registry.addResourceHandler("/pages/**")
                .addResourceLocations("classpath:/static/pages/")
                .setCacheControl(noCache);
        registry.addResourceHandler("/fragments/**")
                .addResourceLocations("classpath:/static/fragments/")
                .setCacheControl(noCache);
    }
}

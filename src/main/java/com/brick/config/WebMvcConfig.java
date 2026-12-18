package com.brick.config;

import lombok.RequiredArgsConstructor;
import org.springframework.context.annotation.Configuration;
import org.springframework.core.env.Environment;
import org.springframework.core.env.Profiles;
import org.springframework.web.servlet.config.annotation.ResourceHandlerRegistry;
import org.springframework.web.servlet.config.annotation.WebMvcConfigurer;

import java.nio.file.Paths;

@Configuration
@RequiredArgsConstructor
public class WebMvcConfig implements WebMvcConfigurer {

    private final Environment environment;

    @Override
    public void addResourceHandlers(ResourceHandlerRegistry registry) {
        if (environment.acceptsProfiles(Profiles.of("dev", "local"))) {
            String devUsePath = Paths.get("dev use").toAbsolutePath().toUri().toString();
            String location = devUsePath.endsWith("/") ? devUsePath : devUsePath + "/";
            registry.addResourceHandler("/dev use/**", "/dev%20use/**", "/dev-use/**", "/devuse/**")
                    .addResourceLocations(location);
        }

        String avatarUploads = Paths.get("uploads", "avatars").toAbsolutePath().toUri().toString();
        registry.addResourceHandler("/uploads/avatars/**")
                .addResourceLocations(avatarUploads.endsWith("/") ? avatarUploads : avatarUploads + "/");

        String docUploads = Paths.get("uploads", "project-docs").toAbsolutePath().toUri().toString();
        registry.addResourceHandler("/uploads/project-docs/**")
                .addResourceLocations(docUploads.endsWith("/") ? docUploads : docUploads + "/");
    }
}

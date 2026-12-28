package com.campustrace.config;

import org.springframework.context.annotation.Configuration;
import org.springframework.core.io.FileSystemResource;
import org.springframework.core.io.Resource;
import org.springframework.web.servlet.config.annotation.ResourceHandlerRegistry;
import org.springframework.web.servlet.config.annotation.ViewControllerRegistry;
import org.springframework.web.servlet.config.annotation.WebMvcConfigurer;
import org.springframework.web.servlet.resource.PathResourceResolver;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;

@Configuration
public class WebConfig implements WebMvcConfigurer {

    @Override
    public void addViewControllers(ViewControllerRegistry registry) {
        registry.addViewController("/").setViewName("forward:/index.html");
    }

    @Override
    public void addResourceHandlers(ResourceHandlerRegistry registry) {
        Path distDir = Paths.get("client", "dist").toAbsolutePath();
        if (!Files.exists(distDir)) {
            return;
        }
        String location = distDir.toUri().toString();
        registry.addResourceHandler("/**")
                .addResourceLocations(location)
                .resourceChain(true)
                .addResolver(new PathResourceResolver() {
                    @Override
                    protected Resource getResource(String resourcePath, Resource locationRes) throws IOException {
                        if (resourcePath.startsWith("api/")) {
                            return null;
                        }
                        if (resourcePath.isEmpty()) {
                            Path indexPath = distDir.resolve("index.html");
                            return Files.exists(indexPath) ? new FileSystemResource(indexPath) : null;
                        }
                        Resource requested = locationRes.createRelative(resourcePath);
                        if (requested.exists() && requested.isReadable()) {
                            return requested;
                        }
                        Path indexPath = distDir.resolve("index.html");
                        return Files.exists(indexPath) ? new FileSystemResource(indexPath) : null;
                    }
                });
    }
}

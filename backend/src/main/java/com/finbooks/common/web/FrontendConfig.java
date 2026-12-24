package com.finbooks.common.web;

import java.io.IOException;
import java.time.Duration;

import org.springframework.context.annotation.Configuration;
import org.springframework.core.io.Resource;
import org.springframework.http.CacheControl;
import org.springframework.web.servlet.config.annotation.ResourceHandlerRegistry;
import org.springframework.web.servlet.config.annotation.WebMvcConfigurer;
import org.springframework.web.servlet.resource.PathResourceResolver;

/**
 * Serves the built React app (frontend/dist, copied into classpath:/static/ by the
 * Dockerfile), so one server answers both the pages and /api from the same address:
 * no CORS, one thing to deploy.
 *
 * React Router draws pages like /invoices/12 in the browser; the server has no such file.
 * Any path that is not a file, /api or /actuator gets index.html, and the app takes over.
 *
 * Caching: files in /assets have a hash in their name (index-BZzeOtKD.js), so a new build
 * gets new names and they can be kept for a year. index.html must always be checked again,
 * or browsers would keep loading an old build.
 *
 * In development nothing is in /static: Vite serves the app on 5173 and this does nothing.
 */
@Configuration
public class FrontendConfig implements WebMvcConfigurer {

    private static final String STATIC = "classpath:/static/";

    @Override
    public void addResourceHandlers(ResourceHandlerRegistry registry) {
        registry.addResourceHandler("/assets/**")
                .addResourceLocations(STATIC + "assets/")
                .setCacheControl(CacheControl.maxAge(Duration.ofDays(365)).cachePublic().immutable());

        registry.addResourceHandler("/**")
                .addResourceLocations(STATIC)
                .setCacheControl(CacheControl.noCache())
                .resourceChain(true)
                .addResolver(new SpaFallbackResolver());
    }

    /** A real file if there is one; otherwise index.html, except for API and Actuator paths. */
    static final class SpaFallbackResolver extends PathResourceResolver {
        @Override
        protected Resource getResource(String resourcePath, Resource location) throws IOException {
            Resource file = location.createRelative(resourcePath);
            if (file.exists() && file.isReadable()) {
                return file;
            }
            if (resourcePath.startsWith("api/") || resourcePath.startsWith("actuator/")
                    || resourcePath.startsWith("assets/")) {
                return null;   // a missing API route or asset is a real 404, not the app
            }
            Resource index = location.createRelative("index.html");
            return index.exists() ? index : null;
        }
    }
}

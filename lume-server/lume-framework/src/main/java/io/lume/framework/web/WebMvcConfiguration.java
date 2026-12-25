package io.lume.framework.web;

import cn.dev33.satoken.interceptor.SaInterceptor;
import cn.dev33.satoken.router.SaHttpMethod;
import cn.dev33.satoken.router.SaRouter;
import cn.dev33.satoken.stp.StpUtil;
import io.lume.framework.security.SecurityProperties;
import jakarta.annotation.PostConstruct;
import lombok.RequiredArgsConstructor;
import org.springframework.context.annotation.Configuration;
import org.springframework.web.servlet.config.annotation.CorsRegistry;
import org.springframework.web.servlet.config.annotation.InterceptorRegistry;
import org.springframework.web.servlet.config.annotation.WebMvcConfigurer;

/**
 * Web MVC configuration: explicit CORS rules and Sa-Token route protection.
 */
@Configuration
@RequiredArgsConstructor
public class WebMvcConfiguration implements WebMvcConfigurer {

    private final SecurityProperties securityProperties;
    private final CorsProperties corsProperties;

    @PostConstruct
    void initTrustedProxies() {
        HttpRequestUtils.configureTrustedProxies(securityProperties.getTrustedProxies());
    }

    @Override
    public void addInterceptors(InterceptorRegistry registry) {
        registry.addInterceptor(new SaInterceptor(handler ->
                SaRouter.notMatch(SaHttpMethod.OPTIONS).check(r -> StpUtil.checkLogin())))
            .addPathPatterns("/api/**")
            .excludePathPatterns(securityProperties.getPublicPaths());
    }

    @Override
    public void addCorsMappings(CorsRegistry registry) {
        registry.addMapping("/api/**")
            .allowedOrigins(corsProperties.getAllowedOrigins().toArray(String[]::new))
            .allowedMethods("GET", "POST", "PUT", "PATCH", "DELETE", "OPTIONS")
            .allowedHeaders("*")
            .exposedHeaders(TraceIdFilter.HEADER_NAME)
            .allowCredentials(true)
            .maxAge(3600);
    }
}

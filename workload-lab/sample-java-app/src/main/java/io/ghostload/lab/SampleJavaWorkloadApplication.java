package io.ghostload.lab;

import io.ghostload.sdk.GhostloadClient;
import io.ghostload.sdk.GhostloadConfig;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.context.annotation.Bean;
import org.springframework.web.servlet.config.annotation.CorsRegistry;
import org.springframework.web.servlet.config.annotation.WebMvcConfigurer;

@SpringBootApplication
public class SampleJavaWorkloadApplication {

    public static void main(String[] args) {
        SpringApplication.run(SampleJavaWorkloadApplication.class, args);
    }

    @Bean(destroyMethod = "close")
    public GhostloadClient ghostloadClient(
            @Value("${ghostload.lab.control-plane-url:http://localhost:8080}") String controlPlaneUrl,
            @Value("${ghostload.lab.api-key:}") String apiKey,
            @Value("${ghostload.lab.service-name:catalog-query-service}") String serviceName) {
        return new GhostloadClient(GhostloadConfig.defaults(controlPlaneUrl, apiKey, serviceName));
    }

    @Bean
    public WebMvcConfigurer corsConfigurer() {
        return new WebMvcConfigurer() {
            @Override
            public void addCorsMappings(CorsRegistry registry) {
                registry.addMapping("/**")
                        .allowedOriginPatterns("http://localhost:*", "http://127.0.0.1:*")
                        .allowedMethods("GET", "POST", "OPTIONS");
            }
        };
    }
}

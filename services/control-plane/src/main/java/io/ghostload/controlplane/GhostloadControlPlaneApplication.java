package io.ghostload.controlplane;

import io.ghostload.controlplane.config.GhostloadProperties;
import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.boot.context.properties.EnableConfigurationProperties;

@SpringBootApplication
@EnableConfigurationProperties(GhostloadProperties.class)
public class GhostloadControlPlaneApplication {
    public static void main(String[] args) {
        SpringApplication.run(GhostloadControlPlaneApplication.class, args);
    }
}

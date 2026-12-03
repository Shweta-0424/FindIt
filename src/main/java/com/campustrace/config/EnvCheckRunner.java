package com.campustrace.config;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.context.annotation.Profile;
import org.springframework.core.env.Environment;
import org.springframework.stereotype.Component;

import java.util.ArrayList;
import java.util.List;

@Component
@Profile("!test")
public class EnvCheckRunner implements ApplicationRunner {

    private static final Logger log = LoggerFactory.getLogger(EnvCheckRunner.class);

    private static final List<String> REQUIRED_ENVS = List.of(
            "MONGO_URI",
            "JWT_SECRET",
            "CLOUDINARY_CLOUD_NAME",
            "CLOUDINARY_API_KEY",
            "CLOUDINARY_API_SECRET"
    );

    private final Environment environment;

    public EnvCheckRunner(Environment environment) {
        this.environment = environment;
    }

    @Override
    public void run(ApplicationArguments args) {
        List<String> missing = new ArrayList<>();
        for (String key : REQUIRED_ENVS) {
            String val = environment.getProperty(key);
            if (val == null || val.isBlank()) {
                missing.add(key);
            }
        }

        if (!missing.isEmpty()) {
            log.error("FATAL ERROR: Missing required environment variables: {}", missing);
            log.error("Please set these in your .env file or environment before starting the server.");
            System.exit(1);
        }

        log.info("CampusTrace environment verified and server ready.");
    }
}

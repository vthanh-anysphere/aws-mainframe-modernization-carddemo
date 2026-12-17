package com.example.modernization;

import java.util.Arrays;
import org.springframework.boot.SpringApplication;
import org.springframework.boot.WebApplicationType;
import org.springframework.boot.autoconfigure.SpringBootApplication;

/**
 * One artifact, two modes: with {@code --job=<JOBNAME>} it runs that batch job without a web
 * server and exits with the job's return code; otherwise it serves the CICS facade.
 */
@SpringBootApplication
public class Application {
    public static void main(String[] args) {
        boolean batch = Arrays.stream(args).anyMatch(a -> a.startsWith("--job="));
        SpringApplication app = new SpringApplication(Application.class);
        if (batch) {
            app.setWebApplicationType(WebApplicationType.NONE);
            System.exit(SpringApplication.exit(app.run(args)));
        }
        app.run(args);
    }
}

package com.example.carddemo;

import java.util.Arrays;
import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.context.ConfigurableApplicationContext;

@SpringBootApplication
public class ModernizationApplication {

    public static void main(String[] args) {
        ConfigurableApplicationContext context = SpringApplication.run(ModernizationApplication.class, args);
        if (Arrays.stream(args).anyMatch(a -> a.startsWith("--job="))) {
            // A batch step ends the JVM with the step's return code, as the job scheduler expects.
            System.exit(SpringApplication.exit(context));
        }
    }
}

package com.carddemo.modernization;

import java.util.Arrays;
import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.context.ConfigurableApplicationContext;

@SpringBootApplication
public class ModernizationApplication {

    public static void main(String[] args) {
        ConfigurableApplicationContext context = SpringApplication.run(ModernizationApplication.class, args);
        if (Arrays.stream(args).anyMatch(a -> a.startsWith("--job="))) {
            // A batch job ends the process with the step return code its ExitCodeGenerator reports.
            System.exit(SpringApplication.exit(context));
        }
    }
}

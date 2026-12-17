package com.example.modernization.poc.cobtupdt;

import java.io.IOException;
import java.io.PrintWriter;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.boot.ExitCodeGenerator;
import org.springframework.stereotype.Component;

/**
 * Job MNTTRDB2 (app/app-transaction-type-db2/jcl/MNTTRDB2.jcl), step STEP1:
 * {@code --job=MNTTRDB2 --INPFILE=<path> --SYSOUT=<path>}. The DD names are the JCL's; the
 * DISPLAY output goes to the SYSOUT file, never to stdout.
 */
@Component
public class MntTrDb2Job implements ApplicationRunner, ExitCodeGenerator {
    private final CobtupdtService service;
    private int exitCode = 0;

    public MntTrDb2Job(CobtupdtService service) {
        this.service = service;
    }

    @Override
    public void run(ApplicationArguments args) throws Exception {
        if (!"MNTTRDB2".equals(single(args, "job"))) {
            return;
        }
        Path inpfile = Path.of(required(args, "INPFILE"));
        Path sysout = Path.of(required(args, "SYSOUT"));
        try (PrintWriter out = new PrintWriter(Files.newBufferedWriter(sysout, StandardCharsets.US_ASCII))) {
            exitCode = service.run(inpfile, out);
        } catch (IOException e) {
            throw new IllegalStateException("cannot write SYSOUT " + sysout, e);
        }
    }

    @Override
    public int getExitCode() {
        return exitCode;
    }

    private static String single(ApplicationArguments args, String name) {
        List<String> v = args.getOptionValues(name);
        return v == null || v.isEmpty() ? null : v.get(0);
    }

    private static String required(ApplicationArguments args, String name) {
        String v = single(args, name);
        if (v == null) {
            throw new IllegalArgumentException("--" + name + "=<path> is required for job MNTTRDB2");
        }
        return v;
    }
}

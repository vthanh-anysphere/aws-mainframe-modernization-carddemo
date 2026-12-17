package com.example.modernization.poc.cobtupdt;

import com.example.modernization.shared.BusinessRule;
import java.io.BufferedReader;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.charset.Charset;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Iterator;
import java.util.List;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Component;
import org.springframework.transaction.support.TransactionOperations;

/**
 * Job MNTTRDB2 (app/app-transaction-type-db2/jcl/MNTTRDB2.jcl): IKJEFT01 / DSN RUN PROGRAM(COBTUPDT).
 * {@code --input=<INPFILE>} (or a directory holding {@code INPFILE}) and {@code --output=<dir>}; SYSTSPRT goes to
 * {@code <dir>/SYSTSPRT.txt} and the step return code to {@code <dir>/RETURN-CODE.txt}. INPFILE is RECORDING MODE F:
 * fixed 53-byte records with no record separators. The whole run is one transaction committed at the end.
 */
@Component
@ConditionalOnProperty(name = "carddemo.job", havingValue = "MNTTRDB2")
public class MntTrDb2JobRunner implements ApplicationRunner {

    static final String SYSTSPRT = "SYSTSPRT.txt";
    static final String RETURN_CODE = "RETURN-CODE.txt";
    static final String ABEND = "ABEND";
    static final String INPFILE = "INPFILE";
    /** Single-byte so that one record byte is one character, as in the 53-byte fixed record. */
    static final Charset FILE_CHARSET = StandardCharsets.ISO_8859_1;

    private final Cobtupdt cobtupdt;
    private final TransactionOperations transaction;

    public MntTrDb2JobRunner(Cobtupdt cobtupdt, TransactionOperations transaction) {
        this.cobtupdt = cobtupdt;
        this.transaction = transaction;
    }

    @Override
    @BusinessRule("BR-COBTUPDT-008")
    @BusinessRule("BR-COBTUPDT-012")
    public void run(ApplicationArguments args) throws IOException {
        Path input = Path.of(required(args, "input"));
        if (Files.isDirectory(input)) {
            input = input.resolve(INPFILE);
        }
        Path output = Path.of(required(args, "output"));
        Files.createDirectories(output);

        BufferedReader reader;
        try {
            reader = Files.newBufferedReader(input, FILE_CHARSET);
        } catch (IOException e) {
            // Legacy keeps reading an unopened file and never reaches end of file; the step is
            // eventually cancelled and its unit of work backed out. Stop here with nothing applied.
            write(output, List.of(Cobtupdt.OPEN_FILE_NOT_OK), ABEND);
            return;
        }
        try (reader) {
            Cobtupdt.RunResult result = transaction.execute(status -> cobtupdt.run(lines(reader)));
            write(output, result.displayLines(), Integer.toString(result.returnCode()));
        }
    }

    private static Iterable<String> lines(BufferedReader reader) {
        return () -> new Iterator<>() {
            private String next = read();

            private String read() {
                char[] record = new char[InputRecord.LENGTH];
                int filled = 0;
                try {
                    while (filled < record.length) {
                        int n = reader.read(record, filled, record.length - filled);
                        if (n < 0) {
                            break;
                        }
                        filled += n;
                    }
                } catch (IOException e) {
                    throw new UncheckedIOException(e);
                }
                return filled == 0 ? null : new String(record, 0, filled);
            }

            @Override
            public boolean hasNext() {
                return next != null;
            }

            @Override
            public String next() {
                String current = next;
                next = read();
                return current;
            }
        };
    }

    private static void write(Path dir, List<String> lines, String returnCode) throws IOException {
        StringBuilder sb = new StringBuilder();
        for (String l : lines) {
            sb.append(l).append('\n');
        }
        Files.writeString(dir.resolve(SYSTSPRT), sb, FILE_CHARSET);
        Files.writeString(dir.resolve(RETURN_CODE), returnCode + "\n", FILE_CHARSET);
    }

    private static String required(ApplicationArguments args, String name) {
        List<String> v = args.getOptionValues(name);
        if (v == null || v.isEmpty() || v.get(0).isBlank()) {
            throw new IllegalArgumentException("missing --" + name + "=<path>");
        }
        return v.get(0);
    }
}

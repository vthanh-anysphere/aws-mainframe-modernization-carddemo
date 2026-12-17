package com.example.modernization.facade;

import com.example.modernization.facade.CicsContract.CicsProgram;
import com.example.modernization.facade.CicsContract.Request;
import com.example.modernization.facade.CicsContract.Response;
import java.util.List;
import java.util.Map;
import java.util.function.Function;
import java.util.stream.Collectors;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RestController;

/**
 * Routes a pseudo-conversational interaction to the migrated program that owns the transaction.
 * An XCTL to a program outside the scope is returned to the caller as {@code ending=XCTL} with
 * {@code xctlProgram}; the screen layer hands it to {@link LegacyNavigation} (boundary decision
 * {@code facade} in modernization/scopes/poc/SCOPE.md).
 */
@RestController
public class CicsFacadeController {
    private final Map<String, CicsProgram> byTransaction;

    public CicsFacadeController(List<CicsProgram> programs) {
        this.byTransaction = programs.stream()
                .collect(Collectors.toMap(CicsProgram::transactionId, Function.identity()));
    }

    @PostMapping("/cics/{transactionId}")
    public ResponseEntity<Response> interact(@PathVariable String transactionId, @RequestBody Request request) {
        CicsProgram program = byTransaction.get(transactionId);
        if (program == null) {
            return ResponseEntity.notFound().build();
        }
        return ResponseEntity.ok(program.handle(request));
    }
}

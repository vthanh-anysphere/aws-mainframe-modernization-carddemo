package com.example.modernization.poc.cobtupdt;

import com.example.modernization.poc.common.SqlCode;
import com.example.modernization.shared.BusinessRule;
import com.example.modernization.shared.cobol.Pic;
import java.util.function.IntSupplier;
import org.springframework.dao.DataAccessException;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.TransactionDefinition;
import org.springframework.transaction.support.TransactionTemplate;

/**
 * PostgreSQL implementation. PostgreSQL aborts the whole transaction after a failed statement,
 * whereas Db2 undoes only that statement; every statement therefore runs in a nested transaction
 * (a JDBC SAVEPOINT inside the job's single transaction) that is rolled back on its own failure.
 */
@Repository
public class JdbcTransactionTypeMaintenance implements TransactionTypeMaintenance {

    static final int TYPE_LENGTH = 2;
    static final int DESCRIPTION_LENGTH = 50;

    private final JdbcClient jdbc;
    private final TransactionTemplate statement;

    public JdbcTransactionTypeMaintenance(JdbcClient jdbc, PlatformTransactionManager txManager) {
        this.jdbc = jdbc;
        this.statement = new TransactionTemplate(txManager);
        this.statement.setPropagationBehavior(TransactionDefinition.PROPAGATION_NESTED);
    }

    @Override
    @BusinessRule("BR-COBTUPDT-003")
    @BusinessRule("BR-COBTUPDT-009")
    @BusinessRule("BR-COBTUPDT-015")
    public int insert(String trType, String trDescription) {
        return execute(() -> {
            jdbc.sql("INSERT INTO transaction_type (tr_type, tr_description) VALUES (:type, :desc)")
                    .param("type", Pic.x(trType, TYPE_LENGTH))
                    .param("desc", Pic.x(trDescription, DESCRIPTION_LENGTH))
                    .update();
            return SqlCode.OK;
        });
    }

    @Override
    @BusinessRule("BR-COBTUPDT-004")
    @BusinessRule("BR-COBTUPDT-006")
    @BusinessRule("BR-COBTUPDT-015")
    public int update(String trType, String trDescription) {
        return execute(() -> {
            int rows = jdbc.sql("UPDATE transaction_type SET tr_description = :desc WHERE tr_type = :type")
                    .param("desc", Pic.x(trDescription, DESCRIPTION_LENGTH))
                    .param("type", Pic.x(trType, TYPE_LENGTH))
                    .update();
            return rows == 0 ? SqlCode.NOT_FOUND : SqlCode.OK;
        });
    }

    @Override
    @BusinessRule("BR-COBTUPDT-005")
    @BusinessRule("BR-COBTUPDT-006")
    public int delete(String trType) {
        return execute(() -> {
            int rows = jdbc.sql("DELETE FROM transaction_type WHERE tr_type = :type")
                    .param("type", Pic.x(trType, TYPE_LENGTH))
                    .update();
            return rows == 0 ? SqlCode.NOT_FOUND : SqlCode.OK;
        });
    }

    private int execute(IntSupplier sql) {
        try {
            Integer code = statement.execute(status -> sql.getAsInt());
            return code == null ? SqlCode.GENERIC_ERROR : code;
        } catch (DataAccessException e) {
            return SqlCode.from(e);
        }
    }
}

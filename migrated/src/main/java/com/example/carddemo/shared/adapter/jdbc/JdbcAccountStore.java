package com.example.carddemo.shared.adapter.jdbc;

import com.example.carddemo.platform.cobol.CobolRounding;
import com.example.carddemo.shared.application.AccountStore;
import com.example.carddemo.shared.domain.Account;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.util.List;
import java.util.Optional;
import javax.sql.DataSource;
import org.springframework.jdbc.core.JdbcTemplate;

/** The account table of V1__shared_account.sql. NUMERIC(12,2) always fits PIC S9(10)V99; a value that does not is a size error. */
public final class JdbcAccountStore implements AccountStore {

    private static final String SELECT = "SELECT acct_id, acct_active_status, acct_curr_bal, acct_credit_limit, acct_cash_credit_limit,"
            + " acct_open_date, acct_expiration_date, acct_reissue_date, acct_curr_cyc_credit, acct_curr_cyc_debit,"
            + " acct_addr_zip, acct_group_id FROM account WHERE acct_id = ?";

    private final JdbcTemplate jdbc;

    public JdbcAccountStore(DataSource dataSource) {
        this.jdbc = new JdbcTemplate(dataSource);
    }

    @Override
    public Optional<Account> findById(long accountId) {
        List<Account> rows = jdbc.query(SELECT, JdbcAccountStore::toAccount, accountId);
        return rows.stream().findFirst();
    }

    private static Account toAccount(ResultSet rs, int row) throws SQLException {
        return new Account(rs.getLong(1), rs.getString(2),
                Account.AMOUNT.storeOnSizeError(rs.getBigDecimal(3), CobolRounding.PROHIBITED),
                Account.AMOUNT.storeOnSizeError(rs.getBigDecimal(4), CobolRounding.PROHIBITED),
                Account.AMOUNT.storeOnSizeError(rs.getBigDecimal(5), CobolRounding.PROHIBITED),
                rs.getString(6), rs.getString(7), rs.getString(8),
                Account.AMOUNT.storeOnSizeError(rs.getBigDecimal(9), CobolRounding.PROHIBITED),
                Account.AMOUNT.storeOnSizeError(rs.getBigDecimal(10), CobolRounding.PROHIBITED),
                rs.getString(11), rs.getString(12));
    }
}

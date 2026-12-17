package com.example.modernization.shared.account;

import com.example.modernization.shared.record.AccountRecord;
import java.util.Optional;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;

@Repository
public class JdbcAccountRepository implements AccountRepository {
    private final JdbcClient jdbc;

    public JdbcAccountRepository(JdbcClient jdbc) {
        this.jdbc = jdbc;
    }

    @Override
    public Optional<AccountRecord> findById(long acctId) {
        return jdbc.sql("""
                SELECT acct_id, acct_active_status, acct_curr_bal, acct_credit_limit, acct_cash_credit_limit,
                       acct_open_date, acct_expiration_date, acct_reissue_date, acct_curr_cyc_credit,
                       acct_curr_cyc_debit, acct_addr_zip, acct_group_id
                  FROM account WHERE acct_id = :id""")
                .param("id", acctId)
                .query((rs, n) -> new AccountRecord(
                        rs.getLong(1), rs.getString(2), rs.getBigDecimal(3), rs.getBigDecimal(4),
                        rs.getBigDecimal(5), rs.getString(6), rs.getString(7), rs.getString(8),
                        rs.getBigDecimal(9), rs.getBigDecimal(10), rs.getString(11), rs.getString(12)))
                .optional();
    }
}

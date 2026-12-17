package com.example.modernization.shared.account;

import com.example.modernization.shared.record.AccountRecord;
import java.util.List;
import java.util.Optional;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.core.RowMapper;
import org.springframework.stereotype.Repository;

/**
 * Read access to the account master (V1__shared_account.sql). Scope poc's boundary decision for
 * AWS.M2.CARDDEMO.ACCTDATA.VSAM.KSDS is legacy-system-of-record, so this repository only reads.
 */
@Repository
public class AccountRepository {
    private static final RowMapper<AccountRecord> MAPPER = (rs, i) -> new AccountRecord(
            rs.getLong("acct_id"),
            rs.getString("acct_active_status"),
            rs.getBigDecimal("acct_curr_bal"),
            rs.getBigDecimal("acct_credit_limit"),
            rs.getBigDecimal("acct_cash_credit_limit"),
            rs.getString("acct_open_date"),
            rs.getString("acct_expiration_date"),
            rs.getString("acct_reissue_date"),
            rs.getBigDecimal("acct_curr_cyc_credit"),
            rs.getBigDecimal("acct_curr_cyc_debit"),
            rs.getString("acct_addr_zip"),
            rs.getString("acct_group_id"));

    private final JdbcTemplate jdbc;

    public AccountRepository(JdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    /** CICS READ FILE('ACCTDAT') RIDFLD(ACCT-ID): keyed read of one account. */
    public Optional<AccountRecord> findById(long acctId) {
        List<AccountRecord> rows = jdbc.query("SELECT * FROM account WHERE acct_id = ?", MAPPER, acctId);
        return rows.stream().findFirst();
    }
}

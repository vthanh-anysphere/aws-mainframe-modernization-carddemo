package com.carddemo.modernization.shared.adapter.jdbc;

import com.carddemo.modernization.shared.application.AcctDataStore;
import com.carddemo.modernization.shared.domain.AccountRecord;
import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.util.Optional;

/** Reads the {@code account} table (V1__shared_account.sql), the reconciled copy of the ACCTDATA KSDS. */
public final class JdbcAcctDataStore implements AcctDataStore {

    private final String url;
    private final String user;
    private final String password;

    public JdbcAcctDataStore(String url, String user, String password) {
        this.url = url;
        this.user = user;
        this.password = password;
    }

    @Override
    public Optional<AccountRecord> findAccount(long acctId) {
        String sql = "SELECT acct_id, acct_active_status, acct_curr_bal, acct_credit_limit, acct_cash_credit_limit, acct_open_date,"
                + " acct_expiraion_date, acct_reissue_date, acct_curr_cyc_credit, acct_curr_cyc_debit, acct_addr_zip, acct_group_id"
                + " FROM account WHERE acct_id = ?";
        try (Connection c = DriverManager.getConnection(url, user, password); PreparedStatement ps = c.prepareStatement(sql)) {
            ps.setLong(1, acctId);
            try (ResultSet rs = ps.executeQuery()) {
                if (!rs.next()) {
                    return Optional.empty();
                }
                return Optional.of(new AccountRecord(rs.getLong(1), rs.getString(2), rs.getBigDecimal(3), rs.getBigDecimal(4),
                        rs.getBigDecimal(5), rs.getString(6), rs.getString(7), rs.getString(8), rs.getBigDecimal(9),
                        rs.getBigDecimal(10), rs.getString(11), rs.getString(12)));
            }
        } catch (SQLException e) {
            throw new IllegalStateException("account read failed", e);
        }
    }
}

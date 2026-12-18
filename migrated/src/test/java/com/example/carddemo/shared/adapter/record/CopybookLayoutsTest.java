package com.example.carddemo.shared.adapter.record;

import static org.assertj.core.api.Assertions.assertThat;

import com.example.carddemo.platform.cobol.FixedRecord;
import com.example.carddemo.shared.domain.Account;
import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import org.junit.jupiter.api.Test;

class CopybookLayoutsTest {

    /** First record of app/data/ASCII/acctdata.txt (300 bytes, ASCII with overpunched signs). */
    private static final String ACCOUNT_1 = "00000000001Y00000001940{00000020200{00000010200{2014-11-202025-05-202025-05-20"
            + "00000000000{00000000000{A000000000" + " ".repeat(10) + " ".repeat(178);

    @Test
    void layoutLengthsMatchTheCopybooks() {
        assertThat(CopybookLayouts.ACCOUNT_RECORD.length()).isEqualTo(300);
        assertThat(CopybookLayouts.CARDDEMO_COMMAREA.length()).isEqualTo(160);
        assertThat(ACCOUNT_1).hasSize(300);
    }

    @Test
    void readsAnExportedAccountRecordAndWritesTheSameBytes() {
        FixedRecord r = CopybookLayouts.ACCOUNT_RECORD.read(ACCOUNT_1.getBytes(StandardCharsets.US_ASCII));
        Account a = CopybookLayouts.toAccount(r);

        assertThat(a.id()).isEqualTo(1L);
        assertThat(a.activeStatus()).isEqualTo("Y");
        assertThat(a.currentBalance().amount()).isEqualByComparingTo(new BigDecimal("194.00"));
        assertThat(a.creditLimit().amount()).isEqualByComparingTo(new BigDecimal("2020.00"));
        assertThat(a.cashCreditLimit().amount()).isEqualByComparingTo(new BigDecimal("1020.00"));
        assertThat(a.openDate()).isEqualTo("2014-11-20");
        assertThat(a.groupId()).isEqualTo("          ");
        assertThat(new String(CopybookLayouts.toAccountRecord(a).toBytes(), StandardCharsets.US_ASCII)).isEqualTo(ACCOUNT_1);
    }
}

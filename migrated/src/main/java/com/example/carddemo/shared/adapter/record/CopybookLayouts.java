package com.example.carddemo.shared.adapter.record;

import com.example.carddemo.platform.cobol.FixedRecord;
import com.example.carddemo.platform.cobol.RecordLayout;
import com.example.carddemo.platform.cobol.ZonedDecimal;
import com.example.carddemo.shared.domain.Account;
import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;

/**
 * Byte layouts of the shared copybooks the business scopes exchange as records. Offsets follow the PIC clauses;
 * files transferred as text use ASCII with overpunched signs.
 */
public final class CopybookLayouts {

    /** app/cpy/CVACT01Y.cpy ACCOUNT-RECORD, RECLN 300. */
    public static final RecordLayout ACCOUNT_RECORD = RecordLayout.builder("ACCOUNT-RECORD", 300, StandardCharsets.US_ASCII,
                    ZonedDecimal.Convention.ASCII_OVERPUNCH)
            .display("ACCT-ID", 0, "9(11)")
            .alphanumeric("ACCT-ACTIVE-STATUS", 11, 1)
            .display("ACCT-CURR-BAL", 12, "S9(10)V99")
            .display("ACCT-CREDIT-LIMIT", 24, "S9(10)V99")
            .display("ACCT-CASH-CREDIT-LIMIT", 36, "S9(10)V99")
            .alphanumeric("ACCT-OPEN-DATE", 48, 10)
            .alphanumeric("ACCT-EXPIRAION-DATE", 58, 10)
            .alphanumeric("ACCT-REISSUE-DATE", 68, 10)
            .display("ACCT-CURR-CYC-CREDIT", 78, "S9(10)V99")
            .display("ACCT-CURR-CYC-DEBIT", 90, "S9(10)V99")
            .alphanumeric("ACCT-ADDR-ZIP", 102, 10)
            .alphanumeric("ACCT-GROUP-ID", 112, 10)
            .build();

    /** app/cpy/COCOM01Y.cpy CARDDEMO-COMMAREA, 160 bytes, passed between the online programs. */
    public static final RecordLayout CARDDEMO_COMMAREA = RecordLayout.builder("CARDDEMO-COMMAREA", 160, StandardCharsets.US_ASCII,
                    ZonedDecimal.Convention.ASCII_OVERPUNCH)
            .alphanumeric("CDEMO-FROM-TRANID", 0, 4)
            .alphanumeric("CDEMO-FROM-PROGRAM", 4, 8)
            .alphanumeric("CDEMO-TO-TRANID", 12, 4)
            .alphanumeric("CDEMO-TO-PROGRAM", 16, 8)
            .alphanumeric("CDEMO-USER-ID", 24, 8)
            .alphanumeric("CDEMO-USER-TYPE", 32, 1)
            .display("CDEMO-PGM-CONTEXT", 33, "9(1)")
            .display("CDEMO-CUST-ID", 34, "9(9)")
            .alphanumeric("CDEMO-CUST-FNAME", 43, 25)
            .alphanumeric("CDEMO-CUST-MNAME", 68, 25)
            .alphanumeric("CDEMO-CUST-LNAME", 93, 25)
            .display("CDEMO-ACCT-ID", 118, "9(11)")
            .alphanumeric("CDEMO-ACCT-STATUS", 129, 1)
            .display("CDEMO-CARD-NUM", 130, "9(16)")
            .alphanumeric("CDEMO-LAST-MAP", 146, 7)
            .alphanumeric("CDEMO-LAST-MAPSET", 153, 7)
            .build();

    private CopybookLayouts() {
    }

    public static Account toAccount(FixedRecord r) {
        return new Account(r.number("ACCT-ID").longValueExact(), r.text("ACCT-ACTIVE-STATUS"),
                r.money("ACCT-CURR-BAL"), r.money("ACCT-CREDIT-LIMIT"), r.money("ACCT-CASH-CREDIT-LIMIT"),
                r.text("ACCT-OPEN-DATE"), r.text("ACCT-EXPIRAION-DATE"), r.text("ACCT-REISSUE-DATE"),
                r.money("ACCT-CURR-CYC-CREDIT"), r.money("ACCT-CURR-CYC-DEBIT"),
                r.text("ACCT-ADDR-ZIP"), r.text("ACCT-GROUP-ID"));
    }

    public static FixedRecord toAccountRecord(Account a) {
        return ACCOUNT_RECORD.blank()
                .withNumber("ACCT-ID", BigDecimal.valueOf(a.id()))
                .withText("ACCT-ACTIVE-STATUS", a.activeStatus())
                .withMoney("ACCT-CURR-BAL", a.currentBalance())
                .withMoney("ACCT-CREDIT-LIMIT", a.creditLimit())
                .withMoney("ACCT-CASH-CREDIT-LIMIT", a.cashCreditLimit())
                .withText("ACCT-OPEN-DATE", a.openDate())
                .withText("ACCT-EXPIRAION-DATE", a.expirationDate())
                .withText("ACCT-REISSUE-DATE", a.reissueDate())
                .withMoney("ACCT-CURR-CYC-CREDIT", a.currentCycleCredit())
                .withMoney("ACCT-CURR-CYC-DEBIT", a.currentCycleDebit())
                .withText("ACCT-ADDR-ZIP", a.addressZip())
                .withText("ACCT-GROUP-ID", a.groupId());
    }
}

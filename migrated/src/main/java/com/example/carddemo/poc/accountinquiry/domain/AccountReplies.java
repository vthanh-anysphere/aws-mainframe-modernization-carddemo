package com.example.carddemo.poc.accountinquiry.domain;

import com.example.carddemo.platform.cobol.BusinessRule;
import com.example.carddemo.platform.cobol.FixedRecord;
import com.example.carddemo.platform.cobol.Money;
import com.example.carddemo.platform.cobol.PicNumber;
import com.example.carddemo.platform.cobol.RecordLayout;
import com.example.carddemo.platform.cobol.ZonedDecimal;
import com.example.carddemo.shared.domain.Account;
import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;

/**
 * The three reply texts of 4000-PROCESS-REQUEST-REPLY (app/app-vsam-mq/cbl/COACCT01.cbl:390-460). Every reply is
 * REPLY-MESSAGE PIC X(1000) (COACCT01.cbl:107), cleared to spaces first (COACCT01.cbl:391).
 */
public final class AccountReplies {

    /** WS-ACCT-RESPONSE amounts, PIC S9(10)V99 DISPLAY (COACCT01.cbl:140-166): the sign is overpunched in the last digit. */
    public static final PicNumber AMOUNT = PicNumber.of("S9(10)V99");

    static final String INVALID_PREFIX = "INVALID REQUEST PARAMETERS ";
    static final String ACCT_ID_LABEL = "ACCT ID : ";
    static final String FUNCTION_LABEL = "FUNCTION : ";

    /** WS-ACCT-RESPONSE (COACCT01.cbl:130-169), 252 bytes, labels from the VALUE clauses. */
    static final RecordLayout WS_ACCT_RESPONSE = RecordLayout.builder("WS-ACCT-RESPONSE", 252, StandardCharsets.US_ASCII,
                    ZonedDecimal.Convention.ASCII_OVERPUNCH)
            .alphanumeric("WS-ACCT-LBL", 0, 13)
            .display("WS-ACCT-ID", 13, "9(11)")
            .alphanumeric("WS-STATUS-LBL", 24, 17)
            .alphanumeric("WS-ACCT-ACTIVE-STATUS", 41, 1)
            .alphanumeric("WS-CURR-BAL-LBL", 42, 10)
            .display("WS-ACCT-CURR-BAL", 52, "S9(10)V99")
            .alphanumeric("WS-CRDT-LMT-LBL", 64, 15)
            .display("WS-ACCT-CREDIT-LIMIT", 79, "S9(10)V99")
            .alphanumeric("WS-CASH-LIMIT-LBL", 91, 13)
            .display("WS-ACCT-CASH-CREDIT-LIMIT", 104, "S9(10)V99")
            .alphanumeric("WS-OPEN-DATE-LBL", 116, 12)
            .alphanumeric("WS-ACCT-OPEN-DATE", 128, 10)
            .alphanumeric("WS-EXPR-DATE-LBL", 138, 12)
            .alphanumeric("WS-ACCT-EXPIRAION-DATE", 150, 10)
            .alphanumeric("WS-REISSUE-DT-LBL", 160, 12)
            .alphanumeric("WS-ACCT-REISSUE-DATE", 172, 10)
            .alphanumeric("WS-CURR-CYC-CREDIT-LBL", 182, 13)
            .display("WS-ACCT-CURR-CYC-CREDIT", 195, "S9(10)V99")
            .alphanumeric("WS-CURR-CYC-DEBIT-LBL", 207, 12)
            .display("WS-ACCT-CURR-CYC-DEBIT", 219, "S9(10)V99")
            .alphanumeric("WS-ACCT-GRP-LBL", 231, 11)
            .alphanumeric("WS-ACCT-GROUP-ID", 242, 10)
            .build();

    static final RecordLayout REPLY_MESSAGE = RecordLayout.builder("REPLY-MESSAGE", RequestBuffer.LENGTH, StandardCharsets.US_ASCII,
                    ZonedDecimal.Convention.ASCII_OVERPUNCH)
            .alphanumeric("REPLY-MESSAGE", 0, RequestBuffer.LENGTH)
            .build();

    private AccountReplies() {
    }

    /** The account found: the MOVEs of COACCT01.cbl:408-425, then MOVE WS-ACCT-RESPONSE TO REPLY-MESSAGE. */
    @BusinessRule({"BR-COACCT01-007", "BR-COACCT01-008"})
    public static String found(Account account) {
        FixedRecord r = WS_ACCT_RESPONSE.blank()
                .withText("WS-ACCT-LBL", "ACCOUNT ID : ")
                .withNumber("WS-ACCT-ID", BigDecimal.valueOf(account.id()))
                .withText("WS-STATUS-LBL", "ACCOUNT STATUS : ")
                .withText("WS-ACCT-ACTIVE-STATUS", account.activeStatus())
                .withText("WS-CURR-BAL-LBL", "BALANCE : ")
                .withMoney("WS-ACCT-CURR-BAL", amount(account.currentBalance()))
                .withText("WS-CRDT-LMT-LBL", "CREDIT LIMIT : ")
                .withMoney("WS-ACCT-CREDIT-LIMIT", amount(account.creditLimit()))
                .withText("WS-CASH-LIMIT-LBL", "CASH LIMIT : ")
                .withMoney("WS-ACCT-CASH-CREDIT-LIMIT", amount(account.cashCreditLimit()))
                .withText("WS-OPEN-DATE-LBL", "OPEN DATE : ")
                .withText("WS-ACCT-OPEN-DATE", account.openDate())
                .withText("WS-EXPR-DATE-LBL", "EXPR DATE : ")
                .withText("WS-ACCT-EXPIRAION-DATE", account.expirationDate())
                .withText("WS-REISSUE-DT-LBL", "REIS DATE : ")
                .withText("WS-ACCT-REISSUE-DATE", account.reissueDate())
                .withText("WS-CURR-CYC-CREDIT-LBL", "CREDIT BAL : ")
                .withMoney("WS-ACCT-CURR-CYC-CREDIT", amount(account.currentCycleCredit()))
                .withText("WS-CURR-CYC-DEBIT-LBL", "DEBIT BAL : ")
                .withMoney("WS-ACCT-CURR-CYC-DEBIT", amount(account.currentCycleDebit()))
                .withText("WS-ACCT-GRP-LBL", "GROUP ID : ")
                .withText("WS-ACCT-GROUP-ID", account.groupId());
        return replyMessage(new String(r.toBytes(), StandardCharsets.US_ASCII));
    }

    /** DFHRESP(NOTFND): STRING 'INVALID REQUEST PARAMETERS ' 'ACCT ID : ' WS-KEY (COACCT01.cbl:429-434). */
    @BusinessRule("BR-COACCT01-009")
    public static String notFound(AccountInquiryRequest request) {
        return replyMessage(INVALID_PREFIX + ACCT_ID_LABEL + request.accountKeyText());
    }

    /** Not INQA or a zero key: the same text plus 'FUNCTION : ' WS-FUNC, with no space before it (COACCT01.cbl:449-455). */
    @BusinessRule("BR-COACCT01-005")
    public static String invalidRequest(AccountInquiryRequest request) {
        return replyMessage(INVALID_PREFIX + ACCT_ID_LABEL + request.accountKeyText() + FUNCTION_LABEL + request.function());
    }

    private static Money amount(Money value) {
        return value.moveTo(AMOUNT);
    }

    private static String replyMessage(String text) {
        return new String(REPLY_MESSAGE.blank().withText("REPLY-MESSAGE", text).toBytes(), StandardCharsets.US_ASCII);
    }
}

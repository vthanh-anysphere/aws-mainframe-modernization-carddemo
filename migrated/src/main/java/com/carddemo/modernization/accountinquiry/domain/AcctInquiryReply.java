package com.carddemo.modernization.accountinquiry.domain;

import com.carddemo.modernization.platform.cobol.BusinessRule;
import com.carddemo.modernization.platform.cobol.CobolRounding;
import com.carddemo.modernization.platform.cobol.FixedRecord;
import com.carddemo.modernization.platform.cobol.Money;
import com.carddemo.modernization.platform.cobol.PicNumber;
import com.carddemo.modernization.platform.cobol.RecordLayout;
import com.carddemo.modernization.shared.domain.AccountRecord;
import java.math.BigDecimal;

/**
 * REPLY-MESSAGE PIC X(1000) as 4000-PROCESS-REQUEST-REPLY builds it (COACCT01.cbl:390-457): MOVE SPACES, then either
 * MOVE WS-ACCT-RESPONSE or a STRING ... DELIMITED BY SIZE. The text is always the full 1,000 characters.
 */
public record AcctInquiryReply(String text) {

    /** WS-ACCT-RESPONSE (COACCT01.cbl:130-169), 252 bytes. */
    public static final int FOUND_LENGTH = 252;

    static final String INVALID_PREFIX = "INVALID REQUEST PARAMETERS ";
    static final String ACCT_ID_LABEL = "ACCT ID : ";
    static final String FUNCTION_LABEL = "FUNCTION : ";

    private static final PicNumber ACCT_ID = PicNumber.of("9(11)");
    private static final PicNumber AMOUNT = PicNumber.of("S9(10)V99");

    private static final RecordLayout RESPONSE = RecordLayout.builder("WS-ACCT-RESPONSE", FOUND_LENGTH,
                    AcctInquiryMessageArea.CHARSET, AcctInquiryMessageArea.ZONED)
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

    public AcctInquiryReply {
        if (text == null || text.length() != AcctInquiryMessageArea.LENGTH) {
            throw new IllegalArgumentException("REPLY-MESSAGE is " + AcctInquiryMessageArea.LENGTH + " characters");
        }
    }

    /** The layout of WS-ACCT-RESPONSE, for adapters and tests that read a found reply back. */
    public static RecordLayout responseLayout() {
        return RESPONSE;
    }

    /**
     * Account found: the eleven fields of the record just read, in the labelled layout, whatever the active status
     * (no field is checked). The VALUE clauses give the labels; every value field is overwritten by a MOVE.
     */
    @BusinessRule({"BR-COACCT01-012", "BR-COACCT01-013", "BR-COACCT01-022"})
    public static AcctInquiryReply found(AccountRecord account) {
        FixedRecord r = RESPONSE.blank()
                .withText("WS-ACCT-LBL", "ACCOUNT ID : ")
                .withText("WS-STATUS-LBL", "ACCOUNT STATUS : ")
                .withText("WS-CURR-BAL-LBL", "BALANCE : ")
                .withText("WS-CRDT-LMT-LBL", "CREDIT LIMIT : ")
                .withText("WS-CASH-LIMIT-LBL", "CASH LIMIT : ")
                .withText("WS-OPEN-DATE-LBL", "OPEN DATE : ")
                .withText("WS-EXPR-DATE-LBL", "EXPR DATE : ")
                .withText("WS-REISSUE-DT-LBL", "REIS DATE : ")
                .withText("WS-CURR-CYC-CREDIT-LBL", "CREDIT BAL : ")
                .withText("WS-CURR-CYC-DEBIT-LBL", "DEBIT BAL : ")
                .withText("WS-ACCT-GRP-LBL", "GROUP ID : ");
        r = r.withMoney("WS-ACCT-ID", ACCT_ID.store(BigDecimal.valueOf(account.acctId()), CobolRounding.TRUNCATION))
                .withText("WS-ACCT-ACTIVE-STATUS", account.activeStatus())
                .withMoney("WS-ACCT-CURR-BAL", amount(account.currBal()))
                .withMoney("WS-ACCT-CREDIT-LIMIT", amount(account.creditLimit()))
                .withMoney("WS-ACCT-CASH-CREDIT-LIMIT", amount(account.cashCreditLimit()))
                .withText("WS-ACCT-OPEN-DATE", account.openDate())
                .withText("WS-ACCT-EXPIRAION-DATE", account.expiraionDate())
                .withText("WS-ACCT-REISSUE-DATE", account.reissueDate())
                .withMoney("WS-ACCT-CURR-CYC-CREDIT", amount(account.currCycCredit()))
                .withMoney("WS-ACCT-CURR-CYC-DEBIT", amount(account.currCycDebit()))
                .withText("WS-ACCT-GROUP-ID", account.groupId());
        return new AcctInquiryReply(AcctInquiryMessageArea.fill(new String(r.toBytes(), AcctInquiryMessageArea.CHARSET)));
    }

    /** NOTFND: 'INVALID REQUEST PARAMETERS ' 'ACCT ID : ' WS-KEY, 48 characters (COACCT01.cbl:428-435). */
    @BusinessRule("BR-COACCT01-014")
    public static AcctInquiryReply notFound(AcctInquiryRequest request) {
        return new AcctInquiryReply(AcctInquiryMessageArea.fill(INVALID_PREFIX + ACCT_ID_LABEL + request.accountKey()));
    }

    /**
     * Not an INQA request with a non-zero key: the same text plus 'FUNCTION : ' WS-FUNC, with no space between the key
     * and the label, 63 characters (COACCT01.cbl:448-457).
     */
    @BusinessRule("BR-COACCT01-010")
    public static AcctInquiryReply invalidRequest(AcctInquiryRequest request) {
        return new AcctInquiryReply(AcctInquiryMessageArea.fill(INVALID_PREFIX + ACCT_ID_LABEL + request.accountKey()
                + FUNCTION_LABEL + request.function()));
    }

    /** MOVE ACCT-... S9(10)V99 TO WS-ACCT-... S9(10)V99: same picture, no rounding. */
    private static Money amount(BigDecimal value) {
        return AMOUNT.store(value, CobolRounding.TRUNCATION);
    }
}

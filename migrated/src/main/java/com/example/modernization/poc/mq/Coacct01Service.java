package com.example.modernization.poc.mq;

import com.example.modernization.common.BusinessRule;
import com.example.modernization.common.Cobol;
import com.example.modernization.shared.account.AccountRepository;
import com.example.modernization.shared.record.AccountRecord;
import java.util.Optional;
import org.springframework.dao.DataAccessException;
import org.springframework.stereotype.Component;

/**
 * COACCT01 (transaction CDRA, app/app-vsam-mq/cbl/COACCT01.cbl): MQ request/reply account inquiry
 * on ACCTDAT. The main loop is in {@link MqRequestReplyProgram}; this class is
 * 4000-PROCESS-REQUEST-REPLY.
 */
@Component
public class Coacct01Service extends MqRequestReplyProgram {
    private static final String INVALID = "INVALID REQUEST PARAMETERS ";

    private final AccountRepository accounts;

    public Coacct01Service(MessageQueue mq, AccountRepository accounts, QueueNames queueNames, MqSettings settings) {
        super(mq, queueNames, settings);
        this.accounts = accounts;
    }

    @Override
    String replyQueue() {
        return queueNames.accountReply();
    }

    @Override
    @BusinessRule("BR-COACCT01-014")
    String retrieveStepName() {
        return "CICS RETREIVE";
    }

    @Override
    @BusinessRule({"BR-COACCT01-001", "BR-COACCT01-002", "BR-COACCT01-006", "BR-COACCT01-007"})
    void processRequestReply(Task task) {
        task.replyMessage = Cobol.pic("", BUFFER_LENGTH);
        String wsFunc = task.requestMsgCopy.substring(0, 4);
        String wsKey = task.requestMsgCopy.substring(4, 15);
        if (wsFunc.equals("INQA") && keyGreaterThanZero(wsKey)) {
            FileRead read = readAccount(wsKey);
            switch (read.resp()) {
                case NORMAL -> {
                    task.replyMessage = Cobol.pic(accountResponse(read.record()), BUFFER_LENGTH);
                    task.putReply();
                }
                case NOTFND -> {
                    task.replyMessage = Cobol.stringInto(task.replyMessage, INVALID + "ACCT ID : " + wsKey);
                    task.putReply();
                }
                case OTHER -> task.fail(read.respCode(), read.resp2Code(), "ERROR WHILE READING ACCTFILE");
            }
        } else {
            task.replyMessage = Cobol.stringInto(task.replyMessage,
                    INVALID + "ACCT ID : " + wsKey + "FUNCTION : " + wsFunc);
            task.putReply();
        }
    }

    /**
     * {@code WS-KEY > ZEROES} on PIC 9(11). For a key that is not all digits the mainframe result
     * depends on compiler options (open question on BR-COACCT01-002); here non-digit characters
     * count as zero.
     */
    @BusinessRule("BR-COACCT01-002")
    static boolean keyGreaterThanZero(String wsKey) {
        return wsKey.chars().anyMatch(c -> c >= '1' && c <= '9');
    }

    enum Resp { NORMAL, NOTFND, OTHER }

    record FileRead(Resp resp, AccountRecord record, int respCode, int resp2Code) {}

    /**
     * EXEC CICS READ DATASET('ACCTDAT ') RIDFLD(WS-CARD-RID-ACCT-ID-X). A key that is not all
     * digits cannot match a numeric account id and reads as not found.
     */
    @BusinessRule("BR-COACCT01-003")
    FileRead readAccount(String wsKey) {
        if (!wsKey.chars().allMatch(c -> c >= '0' && c <= '9')) {
            return new FileRead(Resp.NOTFND, null, 0, 0);
        }
        try {
            Optional<AccountRecord> found = accounts.findById(Long.parseLong(wsKey));
            return found.map(a -> new FileRead(Resp.NORMAL, a, 0, 0))
                    .orElseGet(() -> new FileRead(Resp.NOTFND, null, 0, 0));
        } catch (DataAccessException e) {
            return new FileRead(Resp.OTHER, null, settings.accountFileErrorResp(), settings.accountFileErrorResp2());
        }
    }

    /** WS-ACCT-RESPONSE (252 characters): labels and values with no separators. */
    @BusinessRule({"BR-COACCT01-004", "BR-COACCT01-005"})
    static String accountResponse(AccountRecord a) {
        return "ACCOUNT ID : " + String.format("%011d", a.acctId() % 100_000_000_000L)
                + "ACCOUNT STATUS : " + Cobol.pic(a.acctActiveStatus(), 1)
                + "BALANCE : " + Zoned.signed(a.acctCurrBal(), 10, 2)
                + "CREDIT LIMIT : " + Zoned.signed(a.acctCreditLimit(), 10, 2)
                + "CASH LIMIT : " + Zoned.signed(a.acctCashCreditLimit(), 10, 2)
                + "OPEN DATE : " + Cobol.pic(a.acctOpenDate(), 10)
                + "EXPR DATE : " + Cobol.pic(a.acctExpirationDate(), 10)
                + "REIS DATE : " + Cobol.pic(a.acctReissueDate(), 10)
                + "CREDIT BAL : " + Zoned.signed(a.acctCurrCycCredit(), 10, 2)
                + "DEBIT BAL : " + Zoned.signed(a.acctCurrCycDebit(), 10, 2)
                + "GROUP ID : " + Cobol.pic(a.acctGroupId(), 10);
    }
}

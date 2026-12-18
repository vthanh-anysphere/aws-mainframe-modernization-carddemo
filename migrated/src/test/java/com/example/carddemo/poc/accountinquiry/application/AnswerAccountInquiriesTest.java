package com.example.carddemo.poc.accountinquiry.application;

import static org.assertj.core.api.Assertions.assertThat;

import com.example.carddemo.poc.accountinquiry.adapter.memory.InMemoryQueueManager;
import com.example.carddemo.poc.accountinquiry.adapter.store.StoreBackedAccountFile;
import com.example.carddemo.shared.adapter.record.CopybookLayouts;
import com.example.carddemo.shared.domain.Account;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Duration;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/**
 * Transaction CDRA end to end over the in-memory queue manager and the accounts of app/data/ASCII/acctdata.txt.
 * Characterisation tests derived from app/app-vsam-mq/cbl/COACCT01.cbl: CICS and MQ cannot run here, so there are
 * no golden captures.
 */
class AnswerAccountInquiriesTest {

    /** The request queue the module README defines (app/app-vsam-mq/README.md:53); the program takes it from the trigger. */
    static final String REQUEST_QUEUE = "CARDDEMO.REQUEST.QUEUE";
    /** COACCT01.cbl:198. */
    static final String REPLY_QUEUE = "CARD.DEMO.REPLY.ACCT";
    /** COACCT01.cbl:294. */
    static final String ERROR_QUEUE = "CARD.DEMO.ERROR";
    /** COACCT01.cbl:198, 294 and 336 (MOVE 5000 TO MQGMO-WAITINTERVAL). */
    static final ServiceSettings LEGACY = new ServiceSettings(REPLY_QUEUE, ERROR_QUEUE, Duration.ofMillis(5000));
    /**
     * The outcome of a successful call in these tests. CMQV is not in the export, so -1 stands for "whatever the queue
     * manager returns": it is no MQ value, and no assertion in this class depends on it.
     */
    static final MqOutcome PLACEHOLDER_OK = MqOutcome.succeeded(-1, -1);
    static final Path ACCTDATA = Path.of("..", "app", "data", "ASCII", "acctdata.txt");

    static Map<Long, Account> exportedAccounts() {
        Map<Long, Account> accounts = new LinkedHashMap<>();
        for (String line : exportLines()) {
            Account a = CopybookLayouts.toAccount(CopybookLayouts.ACCOUNT_RECORD.read(line.getBytes(StandardCharsets.US_ASCII)));
            accounts.put(a.id(), a);
        }
        return accounts;
    }

    static List<String> exportLines() {
        try {
            return Files.readAllLines(ACCTDATA, StandardCharsets.US_ASCII).stream().filter(l -> !l.isEmpty()).toList();
        } catch (IOException e) {
            throw new IllegalStateException("cannot read " + ACCTDATA, e);
        }
    }

    static AnswerAccountInquiries service(InMemoryQueueManager mq, TriggerSource trigger, AccountFile accounts) {
        return new AnswerAccountInquiries(trigger, mq.requestQueue(), mq.replyQueue(), mq.errorQueue(), accounts, mq.unitOfWork(), LEGACY);
    }

    static AccountFile exportFile() {
        Map<Long, Account> accounts = exportedAccounts();
        return new StoreBackedAccountFile(id -> Optional.ofNullable(accounts.get(id)));
    }

    @Test
    @DisplayName("BR-COACCT01-001 BR-COACCT01-013 BR-COACCT01-014 open order, a syncpoint before every get but the first, close order")
    void requestReplyCycle() {
        InMemoryQueueManager mq = new InMemoryQueueManager(PLACEHOLDER_OK);
        // The requester asks for replies on another queue (CODATE01.cbl:147); COACCT01 saves it and ignores it.
        mq.enqueue(REQUEST_QUEUE, new RequestMessage("INQA00000000001", "MSG-1", "CORREL-1", "CARD.DEMO.REPLY.DATE"));
        mq.enqueue(REQUEST_QUEUE, new RequestMessage("INQA00000000051", "MSG-2", "CORREL-2", "CARD.DEMO.REPLY.DATE"));

        ServiceRun run = service(mq, mq.trigger(REQUEST_QUEUE), exportFile()).run();

        assertThat(mq.journal()).containsExactly(
                "MQOPEN CARD.DEMO.ERROR", "RETRIEVE", "MQOPEN CARDDEMO.REQUEST.QUEUE", "MQOPEN CARD.DEMO.REPLY.ACCT",
                "MQGET CARDDEMO.REQUEST.QUEUE", "MQPUT CARD.DEMO.REPLY.ACCT",
                "SYNCPOINT", "MQGET CARDDEMO.REQUEST.QUEUE", "MQPUT CARD.DEMO.REPLY.ACCT",
                "SYNCPOINT", "MQGET CARDDEMO.REQUEST.QUEUE",
                "MQCLOSE CARDDEMO.REQUEST.QUEUE", "MQCLOSE CARD.DEMO.REPLY.ACCT", "MQCLOSE CARD.DEMO.ERROR");
        assertThat(run).isEqualTo(new ServiceRun(ServiceRun.Ending.NO_MORE_MESSAGES, List.of(), 2));
        assertThat(mq.delivered("CARD.DEMO.REPLY.DATE")).isEmpty();
        assertThat(mq.delivered(ERROR_QUEUE)).isEmpty();
    }

    @Test
    @DisplayName("BR-COACCT01-013 BR-COACCT01-014 no request at all: no syncpoint, queues closed, normal end")
    void emptyQueue() {
        InMemoryQueueManager mq = new InMemoryQueueManager(PLACEHOLDER_OK);
        ServiceRun run = service(mq, mq.trigger(REQUEST_QUEUE), exportFile()).run();
        assertThat(mq.journal()).doesNotContain("SYNCPOINT").endsWith("MQGET CARDDEMO.REQUEST.QUEUE",
                "MQCLOSE CARDDEMO.REQUEST.QUEUE", "MQCLOSE CARD.DEMO.REPLY.ACCT", "MQCLOSE CARD.DEMO.ERROR");
        assertThat(run.ending()).isEqualTo(ServiceRun.Ending.NO_MORE_MESSAGES);
        assertThat(run.messagesCounted()).isZero();
    }

    @Test
    @DisplayName("BR-COACCT01-011 each reply is 1000 characters and carries the request's message id and correlation id")
    void replyCorrelation() {
        InMemoryQueueManager mq = new InMemoryQueueManager(PLACEHOLDER_OK);
        mq.enqueue(REQUEST_QUEUE, new RequestMessage("INQA00000000001", "MSG-1", "CORREL-1", ""));
        mq.enqueue(REQUEST_QUEUE, new RequestMessage("XXXX", "MSG-2", "CORREL-2", ""));

        service(mq, mq.trigger(REQUEST_QUEUE), exportFile()).run();

        assertThat(mq.replies()).extracting(ReplyMessage::messageId).containsExactly("MSG-1", "MSG-2");
        assertThat(mq.replies()).extracting(ReplyMessage::correlationId).containsExactly("CORREL-1", "CORREL-2");
        assertThat(mq.replies()).allSatisfy(r -> assertThat(r.body()).hasSize(1000));
    }

    @Test
    @DisplayName("BR-COACCT01-006 BR-COACCT01-007 BR-COACCT01-008 every exported account is answered with its stored fields, unedited")
    void everyExportedAccount() {
        List<String> lines = exportLines();
        assertThat(lines).hasSize(50);
        InMemoryQueueManager mq = new InMemoryQueueManager(PLACEHOLDER_OK);
        for (String line : lines) {
            mq.enqueue(REQUEST_QUEUE, new RequestMessage("INQA" + line.substring(0, 11), "M", "C", ""));
        }

        ServiceRun run = service(mq, mq.trigger(REQUEST_QUEUE), exportFile()).run();

        List<String> replies = mq.delivered(REPLY_QUEUE);
        assertThat(replies).hasSize(50);
        assertThat(run.messagesCounted()).isEqualTo(50);
        for (int i = 0; i < lines.size(); i++) {
            String record = lines.get(i);
            String reply = replies.get(i);
            // CVACT01Y.cpy offsets on the left, WS-ACCT-RESPONSE offsets (COACCT01.cbl:130-169) on the right.
            assertThat(reply.substring(13, 24)).isEqualTo(record.substring(0, 11));
            assertThat(reply.substring(41, 42)).isEqualTo(record.substring(11, 12));
            assertThat(reply.substring(52, 64)).isEqualTo(record.substring(12, 24));
            assertThat(reply.substring(79, 91)).isEqualTo(record.substring(24, 36));
            assertThat(reply.substring(104, 116)).isEqualTo(record.substring(36, 48));
            assertThat(reply.substring(128, 138)).isEqualTo(record.substring(48, 58));
            assertThat(reply.substring(150, 160)).isEqualTo(record.substring(58, 68));
            assertThat(reply.substring(172, 182)).isEqualTo(record.substring(68, 78));
            assertThat(reply.substring(195, 207)).isEqualTo(record.substring(78, 90));
            assertThat(reply.substring(219, 231)).isEqualTo(record.substring(90, 102));
            assertThat(reply.substring(242, 252)).isEqualTo(record.substring(112, 122));
            assertThat(reply.substring(252)).isBlank();
        }
    }

    @Test
    @DisplayName("BR-COACCT01-005 BR-COACCT01-009 invalid and unknown requests get a reply and processing goes on")
    void invalidAndNotFound() {
        InMemoryQueueManager mq = new InMemoryQueueManager(PLACEHOLDER_OK);
        mq.enqueue(REQUEST_QUEUE, new RequestMessage("INQB00000000001", "M1", "C1", ""));
        mq.enqueue(REQUEST_QUEUE, new RequestMessage("INQA00000000051", "M2", "C2", ""));
        mq.enqueue(REQUEST_QUEUE, new RequestMessage("INQA00000000002", "M3", "C3", ""));

        ServiceRun run = service(mq, mq.trigger(REQUEST_QUEUE), exportFile()).run();

        assertThat(mq.delivered(REPLY_QUEUE)).extracting(String::stripTrailing).containsExactly(
                "INVALID REQUEST PARAMETERS ACCT ID : 00000000001FUNCTION : INQB",
                "INVALID REQUEST PARAMETERS ACCT ID : 00000000051",
                // acctdata.txt:2
                "ACCOUNT ID : 00000000002ACCOUNT STATUS : YBALANCE : 00000001580{CREDIT LIMIT : 00000061300{"
                        + "CASH LIMIT : 00000054480{OPEN DATE : 2013-06-19EXPR DATE : 2024-08-11REIS DATE : 2024-08-11"
                        + "CREDIT BAL : 00000000000{DEBIT BAL : 00000000000{GROUP ID :");
        assertThat(run.messagesCounted()).isEqualTo(3);
    }

    @Test
    @DisplayName("BR-COACCT01-004 a request shorter than 15 characters reads the rest of the key from the previous reply")
    void shortRequestAfterAReply() {
        InMemoryQueueManager mq = new InMemoryQueueManager(PLACEHOLDER_OK);
        mq.enqueue(REQUEST_QUEUE, new RequestMessage("INQA00000000001", "M1", "C1", ""));
        mq.enqueue(REQUEST_QUEUE, new RequestMessage("INQA000000000", "M2", "C2", ""));

        service(mq, mq.trigger(REQUEST_QUEUE), exportFile()).run();

        // Positions 14-15 are "00" from "ACCOUNT ID : 00000000001" of the first reply, so the key is zero.
        assertThat(mq.delivered(REPLY_QUEUE).get(1).stripTrailing())
                .isEqualTo("INVALID REQUEST PARAMETERS ACCT ID : 00000000000FUNCTION : INQA");
    }
}

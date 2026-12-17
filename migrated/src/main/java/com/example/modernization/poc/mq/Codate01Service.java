package com.example.modernization.poc.mq;

import com.example.modernization.common.BusinessRule;
import com.example.modernization.common.Cobol;
import java.time.Clock;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Component;

/**
 * CODATE01 (transaction CDRD, app/app-vsam-mq/cbl/CODATE01.cbl): MQ request/reply returning the
 * system date and time. The main loop is in {@link MqRequestReplyProgram}; this class is
 * 4000-PROCESS-REQUEST-REPLY. The clock's zone stands for the CICS region's local time.
 */
@Component
public class Codate01Service extends MqRequestReplyProgram {
    private static final DateTimeFormatter MMDDYYYY = DateTimeFormatter.ofPattern("MM-dd-uuuu");

    private final Clock clock;

    @Autowired
    public Codate01Service(MessageQueue mq, QueueNames queueNames, MqSettings settings, ObjectProvider<Clock> clock) {
        this(mq, queueNames, settings, clock.getIfAvailable(Clock::systemDefaultZone));
    }

    public Codate01Service(MessageQueue mq, QueueNames queueNames, MqSettings settings, Clock clock) {
        super(mq, queueNames, settings);
        this.clock = clock;
    }

    @Override
    String replyQueue() {
        return queueNames.dateReply();
    }

    @Override
    @BusinessRule("BR-CODATE01-010")
    String retrieveStepName() {
        return "CICS RETRIEVE";
    }

    /** The request is copied but never examined; the clock read and formatting are not checked. */
    @Override
    @BusinessRule({"BR-CODATE01-001", "BR-CODATE01-003"})
    void processRequestReply(Task task) {
        task.replyMessage = Cobol.pic("", BUFFER_LENGTH);
        task.replyMessage = Cobol.stringInto(task.replyMessage, dateTimeText());
        task.putReply();
    }

    /** ASKTIME, FORMATTIME MMDDYYYY DATESEP('-') TIME TIMESEP, then the 46-character reply text. */
    @BusinessRule("BR-CODATE01-002")
    String dateTimeText() {
        LocalDateTime now = LocalDateTime.ofInstant(clock.instant(), clock.getZone());
        String sep = settings.timeSeparator();
        String wsMmddyyyy = now.format(MMDDYYYY);
        String wsTime = String.format("%02d%s%02d%s%02d", now.getHour(), sep, now.getMinute(), sep, now.getSecond());
        return "SYSTEM DATE : " + Cobol.pic(wsMmddyyyy, 10) + "SYSTEM TIME : " + Cobol.pic(wsTime, 8);
    }
}

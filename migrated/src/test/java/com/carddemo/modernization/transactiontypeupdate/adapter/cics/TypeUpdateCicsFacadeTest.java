package com.carddemo.modernization.transactiontypeupdate.adapter.cics;

import static org.assertj.core.api.Assertions.assertThat;

import com.carddemo.modernization.shared.domain.CardDemoCommarea;
import com.carddemo.modernization.transactiontypeupdate.application.TypeUpdateRequest;
import com.carddemo.modernization.transactiontypeupdate.application.TypeUpdateResult;
import com.carddemo.modernization.transactiontypeupdate.domain.TypeUpdateCommarea;
import com.carddemo.modernization.transactiontypeupdate.domain.TypeUpdateKey;
import com.carddemo.modernization.transactiontypeupdate.domain.TypeUpdateRow;
import com.carddemo.modernization.transactiontypeupdate.domain.TypeUpdateSqlResult;
import com.carddemo.modernization.transactiontypeupdate.domain.TypeUpdateText;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDateTime;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

class TypeUpdateCicsFacadeTest {

    /** A unit of work whose SELECT returns the given outcome and that records how the task ended. */
    private static final class RecordingUnitOfWork implements TypeUpdateUnitOfWork {
        private final TypeUpdateSqlResult select;
        private final List<String> events = new ArrayList<>();

        RecordingUnitOfWork(TypeUpdateSqlResult select) {
            this.select = select;
        }

        @Override
        public TypeUpdateRow find(String typeCode) {
            events.add("select");
            return TypeUpdateRow.without(select);
        }

        @Override
        public TypeUpdateSqlResult saveDescription(String typeCode, String description) {
            return TypeUpdateSqlResult.ok();
        }

        @Override
        public TypeUpdateSqlResult saveNew(String typeCode, String description) {
            return TypeUpdateSqlResult.ok();
        }

        @Override
        public TypeUpdateSqlResult purge(String typeCode) {
            return TypeUpdateSqlResult.ok();
        }

        @Override
        public void commit() {
            events.add("commit");
        }

        @Override
        public void backout() {
            events.add("backout");
        }

        @Override
        public void close() {
            events.add("close");
        }
    }

    private static final TypeUpdateSystemClock CLOCK =
            new TypeUpdateSystemClock(Clock.fixed(Instant.parse("2026-03-07T14:05:09Z"), ZoneOffset.UTC));

    private static TypeUpdateRequest lookup(String code) {
        CardDemoCommarea c = CardDemoCommarea.initial().withPgmContext(CardDemoCommarea.PGM_REENTER);
        return TypeUpdateRequest.keyPress(TypeUpdateKey.ENTER, code, TypeUpdateText.lowValues(50), c,
                TypeUpdateCommarea.initial());
    }

    @Test
    @DisplayName("BR-COTRTUPC-040: a normal task end (RETURN TRANSID CTTU) takes a syncpoint")
    void normalEndCommits() {
        RecordingUnitOfWork uow = new RecordingUnitOfWork(TypeUpdateSqlResult.notFound());
        TypeUpdateResult r = new TypeUpdateCicsFacade(() -> uow, CLOCK).task(lookup("07"));
        assertThat(r).isInstanceOf(TypeUpdateResult.Shown.class);
        assertThat(uow.events).containsExactly("select", "commit", "close");
        assertThat(TypeUpdateCicsFacade.TRANSACTION).isEqualTo("CTTU");
        assertThat(((TypeUpdateResult.Shown) r).screen().currentDate()).isEqualTo("03/07/26");
    }

    @Test
    @DisplayName("BR-COTRTUPC-035: an abend backs the unit of work out")
    void abendBacksOut() {
        RecordingUnitOfWork uow = new RecordingUnitOfWork(TypeUpdateSqlResult.unmapped("57014", "canceling statement"));
        TypeUpdateResult r = new TypeUpdateCicsFacade(() -> uow, CLOCK).task(lookup("01"));
        assertThat(r).isInstanceOf(TypeUpdateResult.Abended.class);
        assertThat(uow.events).containsExactly("select", "backout", "close");
    }

    @Test
    @DisplayName("BR-COTRTUPC-001: the clock adapter reads the region's local date and time")
    void clockReadsLocalTime() {
        assertThat(CLOCK.now()).isEqualTo(LocalDateTime.of(2026, 3, 7, 14, 5, 9));
    }
}

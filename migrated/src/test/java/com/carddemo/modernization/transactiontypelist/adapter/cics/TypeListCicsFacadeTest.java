package com.carddemo.modernization.transactiontypelist.adapter.cics;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.carddemo.modernization.transactiontypelist.application.TypeListCursor;
import com.carddemo.modernization.transactiontypelist.application.TypeListOpened;
import com.carddemo.modernization.transactiontypelist.application.TypeListReply;
import com.carddemo.modernization.transactiontypelist.application.TypeListUnitOfWork;
import com.carddemo.modernization.transactiontypelist.domain.TypeListCount;
import com.carddemo.modernization.transactiontypelist.domain.TypeListCriteria;
import com.carddemo.modernization.transactiontypelist.domain.TypeListFetched;
import com.carddemo.modernization.transactiontypelist.domain.TypeListKey;
import com.carddemo.modernization.transactiontypelist.domain.TypeListMapInput;
import com.carddemo.modernization.transactiontypelist.domain.TypeListSqlStatus;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.Optional;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

class TypeListCicsFacadeTest {

    private static final Clock CLOCK = Clock.fixed(Instant.parse("2026-12-18T09:30:00Z"), ZoneOffset.UTC);

    /** A one-row table whose cursor open can be made to throw, as an unmapped database error does. */
    private static final class Unit implements TypeListUnitOfWork {
        boolean failOpen;
        int commits;
        int rollbacks;
        boolean closed;

        @Override
        public TypeListSqlStatus probe() {
            return TypeListSqlStatus.OK;
        }

        @Override
        public TypeListCount countMatching(TypeListCriteria criteria) {
            return TypeListCount.of(1);
        }

        @Override
        public TypeListOpened openForward(TypeListCriteria criteria, String startKey) {
            if (failOpen) {
                throw new IllegalStateException("SQLSTATE 40P01");
            }
            return new TypeListOpened(TypeListSqlStatus.OK, new TypeListCursor() {
                private boolean done;

                @Override
                public TypeListFetched fetch() {
                    if (done) {
                        return TypeListFetched.failed(TypeListSqlStatus.NOT_FOUND);
                    }
                    done = true;
                    return TypeListFetched.row("01", "Purchase");
                }

                @Override
                public TypeListSqlStatus close() {
                    return TypeListSqlStatus.OK;
                }
            });
        }

        @Override
        public TypeListOpened openBackward(TypeListCriteria criteria, String startKey) {
            return openForward(criteria, startKey);
        }

        @Override
        public TypeListSqlStatus saveDescription(String typeCode, String description) {
            return TypeListSqlStatus.OK;
        }

        @Override
        public TypeListSqlStatus discard(String typeCode) {
            return TypeListSqlStatus.OK;
        }

        @Override
        public void syncpoint() {
            commits++;
        }

        @Override
        public void commit() {
            commits++;
        }

        @Override
        public void rollback() {
            rollbacks++;
        }

        @Override
        public void close() {
            closed = true;
        }
    }

    @Test
    @DisplayName("BR-COTRTLIC-001 BR-COTRTLIC-027 a normal task commits at RETURN and stamps the clock on the screen")
    void normalTaskCommits() {
        Unit unit = new Unit();
        TypeListCicsFacade facade = new TypeListCicsFacade(() -> unit, CLOCK);
        TypeListReply reply = facade.converse(TypeListKey.ENTER, Optional.empty(), Optional.empty(), TypeListMapInput.empty());
        assertThat(reply.kind()).isEqualTo(TypeListReply.Kind.SEND_MAP);
        assertThat(reply.screen().orElseThrow().curtime()).isEqualTo("09:30:00");
        assertThat(unit.commits).isEqualTo(1);
        assertThat(unit.rollbacks).isZero();
        assertThat(unit.closed).isTrue();
    }

    @Test
    @DisplayName("BR-COTRTLIC-025 an unmapped database failure abends the task: the unit of work is backed out")
    void failureRollsBack() {
        Unit unit = new Unit();
        unit.failOpen = true;
        TypeListCicsFacade facade = new TypeListCicsFacade(() -> unit, CLOCK);
        assertThatThrownBy(() -> facade.converse(TypeListKey.ENTER, Optional.empty(), Optional.empty(), TypeListMapInput.empty()))
                .isInstanceOf(IllegalStateException.class);
        assertThat(unit.rollbacks).isEqualTo(1);
        assertThat(unit.commits).isZero();
        assertThat(unit.closed).isTrue();
    }
}

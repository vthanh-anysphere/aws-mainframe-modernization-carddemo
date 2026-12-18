package com.carddemo.modernization.transactiontypelist.adapter.cics;

import com.carddemo.modernization.platform.cobol.BusinessRule;
import com.carddemo.modernization.shared.domain.CardDemoCommarea;
import com.carddemo.modernization.transactiontypelist.application.TypeListInteraction;
import com.carddemo.modernization.transactiontypelist.application.TypeListReply;
import com.carddemo.modernization.transactiontypelist.application.TypeListRequest;
import com.carddemo.modernization.transactiontypelist.application.TypeListUnitOfWork;
import com.carddemo.modernization.transactiontypelist.domain.TypeListCommarea;
import com.carddemo.modernization.transactiontypelist.domain.TypeListKey;
import com.carddemo.modernization.transactiontypelist.domain.TypeListMapInput;
import java.time.Clock;
import java.time.LocalDateTime;
import java.util.Optional;
import java.util.function.Supplier;

/**
 * Runs one CTLI task the way CICS does: a fresh unit of work, the program, then commit when the task ends
 * normally (RETURN or XCTL out of the transaction) and back-out when it fails. A plain class: the caller builds it
 * with a unit-of-work source and a clock, so nothing connects to a database at start-up.
 */
public final class TypeListCicsFacade {

    private final Supplier<? extends TypeListUnitOfWork> units;
    private final Clock clock;

    public TypeListCicsFacade(Supplier<? extends TypeListUnitOfWork> units, Clock clock) {
        this.units = units;
        this.clock = clock;
    }

    /**
     * One terminal interaction. {@code commarea} empty is EIBCALEN = 0; {@code programArea} empty is a caller that
     * passed only the common area.
     */
    @BusinessRule({"BR-COTRTLIC-001", "BR-COTRTLIC-003", "BR-COTRTLIC-004", "BR-COTRTLIC-025", "BR-COTRTLIC-027"})
    public TypeListReply converse(TypeListKey key, Optional<CardDemoCommarea> commarea, Optional<TypeListCommarea> programArea,
            TypeListMapInput map) {
        TypeListRequest request = new TypeListRequest(key, commarea, programArea, map, LocalDateTime.now(clock));
        try (TypeListUnitOfWork unit = units.get()) {
            TypeListReply reply = null;
            try {
                reply = new TypeListInteraction(unit).handle(request);
            } finally {
                if (reply == null) {
                    unit.rollback();
                }
            }
            unit.commit();
            return reply;
        }
    }
}

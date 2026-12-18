package com.carddemo.modernization.transactiontypeupdate.adapter.cics;

import com.carddemo.modernization.platform.cobol.BusinessRule;
import com.carddemo.modernization.transactiontypeupdate.application.TypeUpdateClock;
import com.carddemo.modernization.transactiontypeupdate.application.TypeUpdateRequest;
import com.carddemo.modernization.transactiontypeupdate.application.TypeUpdateResult;
import com.carddemo.modernization.transactiontypeupdate.application.TypeUpdateTransaction;
import com.carddemo.modernization.transactiontypeupdate.domain.TypeUpdateMessages;

/**
 * What CICS does around one CTTU task: attach the transaction, open the task's unit of work, run the program, and
 * end the task. A normal end (RETURN TRANSID or XCTL) takes a syncpoint; an abend backs the unit of work out. The
 * caller routes a {@link TypeUpdateResult.Transferred} result to the named program (the scope's navigation facade
 * for COADM01C) and starts the next key press of a {@link TypeUpdateResult.Shown} result with transaction
 * {@link #TRANSACTION}.
 */
@BusinessRule({"BR-COTRTUPC-035", "BR-COTRTUPC-040"})
public final class TypeUpdateCicsFacade {

    /** The transaction id RETURN TRANSID names for every next key press (COTRTUPC.cbl:566-570). */
    public static final String TRANSACTION = TypeUpdateMessages.THIS_TRANID;

    /** Opens the unit of work of one task. */
    @FunctionalInterface
    public interface UnitsOfWork {
        TypeUpdateUnitOfWork open();
    }

    private final UnitsOfWork units;
    private final TypeUpdateClock clock;

    public TypeUpdateCicsFacade(UnitsOfWork units, TypeUpdateClock clock) {
        this.units = units;
        this.clock = clock;
    }

    public TypeUpdateResult task(TypeUpdateRequest request) {
        try (TypeUpdateUnitOfWork uow = units.open()) {
            TypeUpdateResult result = new TypeUpdateTransaction(uow, clock).handle(request);
            if (result instanceof TypeUpdateResult.Abended) {
                uow.backout();
            } else {
                uow.commit();
            }
            return result;
        }
    }
}

package com.carddemo.modernization.transactiontypeupdate.application;

/** PERFORM ABEND-ROUTINE with ABEND-MSG set by the program (COTRTUPC.cbl:1073-1080). */
final class TypeUpdateAbend extends RuntimeException {

    private static final long serialVersionUID = 1L;

    private final String abendMessage;

    TypeUpdateAbend(String abendMessage) {
        super(abendMessage);
        this.abendMessage = abendMessage;
    }

    String abendMessage() {
        return abendMessage;
    }
}

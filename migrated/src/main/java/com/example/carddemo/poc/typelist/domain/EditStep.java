package com.example.carddemo.poc.typelist.domain;

/** What an edit paragraph may change: the edit switches, the list state it compares against, and the error line. */
public record EditStep(EditResult edits, ListState state, ReturnMessage message) {

    public EditStep with(EditResult e) {
        return new EditStep(e, state, message);
    }

    public EditStep with(ListState s) {
        return new EditStep(edits, s, message);
    }

    public EditStep with(ReturnMessage m) {
        return new EditStep(edits, state, m);
    }
}

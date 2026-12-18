package com.example.carddemo.poc.typeupdate.domain;

/**
 * The one-byte flags of WS-MISC-STORAGE the paragraphs pass to each other within one task (COTRTUPC.cbl:78-103,
 * 125-127). INITIALIZE WS-MISC-STORAGE leaves each of them a space, which none of their 88-levels names, so a flag
 * no paragraph has set yet is neither valid nor in error.
 */
public record EditFlags(char input, char tranFilter, char description, char dataChanged, char tranTypeRead) {

    public static final char LOW_VALUE = ChangeAction.LOW_VALUE;
    public static final char NOT_OK = '0';
    public static final char BLANK = 'B';

    public static EditFlags initialized() {
        return new EditFlags(' ', ' ', ' ', ' ', ' ');
    }

    public EditFlags inputOk() {
        return new EditFlags('0', tranFilter, description, dataChanged, tranTypeRead);
    }

    public EditFlags inputError() {
        return new EditFlags('1', tranFilter, description, dataChanged, tranTypeRead);
    }

    public boolean isInputError() {
        return input == '1';
    }

    public EditFlags withTranFilter(char flag) {
        return new EditFlags(input, flag, description, dataChanged, tranTypeRead);
    }

    public boolean tranFilterIsValid() {
        return tranFilter == LOW_VALUE;
    }

    public boolean tranFilterNotOk() {
        return tranFilter == NOT_OK;
    }

    public boolean tranFilterBlank() {
        return tranFilter == BLANK;
    }

    /** MOVE ... TO WS-NON-KEY-FLAGS: the description flag is that group's only byte. */
    public EditFlags withDescription(char flag) {
        return new EditFlags(input, tranFilter, flag, dataChanged, tranTypeRead);
    }

    public boolean descriptionNotOk() {
        return description == NOT_OK;
    }

    public boolean descriptionBlank() {
        return description == BLANK;
    }

    public EditFlags withDataChanged(char flag) {
        return new EditFlags(input, tranFilter, description, flag, tranTypeRead);
    }

    /** 88 NO-CHANGES-FOUND VALUE '0'. */
    public boolean noChangesFound() {
        return dataChanged == '0';
    }

    /** SET FOUND-TRANTYPE-IN-TABLE TO TRUE; nothing in the program resets it. */
    public EditFlags foundTranType() {
        return new EditFlags(input, tranFilter, description, dataChanged, '1');
    }

    public boolean isTranTypeFound() {
        return tranTypeRead == '1';
    }
}

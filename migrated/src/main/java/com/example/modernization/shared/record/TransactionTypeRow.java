package com.example.modernization.shared.record;

/**
 * DCLTRANSACTION-TYPE host variables (app/app-transaction-type-db2/dcl/DCLTRTYP.dcl:32-46).
 * {@code description} is stored exactly as bound, so legacy writers leave it space padded to 50.
 */
public record TransactionTypeRow(String trType, String description) {
}

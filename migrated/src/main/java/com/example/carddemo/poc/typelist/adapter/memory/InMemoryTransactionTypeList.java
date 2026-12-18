package com.example.carddemo.poc.typelist.adapter.memory;

import com.example.carddemo.platform.cobol.Alphanumeric;
import com.example.carddemo.poc.typelist.application.RowCount;
import com.example.carddemo.poc.typelist.application.TransactionTypeList;
import com.example.carddemo.poc.typelist.domain.CursorFilter;
import com.example.carddemo.poc.typelist.domain.CursorPage;
import com.example.carddemo.poc.typelist.domain.SqlOutcome;
import com.example.carddemo.shared.domain.TransactionType;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.NavigableMap;
import java.util.TreeMap;
import java.util.TreeSet;
import java.util.regex.Pattern;

/**
 * TRANSACTION_TYPE in memory, ordered by code as the cursors' ORDER BY is, with the codes that still have
 * TRANSACTION_TYPE_CATEGORY rows: deleting one of those answers -532, as the RESTRICT foreign key does.
 */
public final class InMemoryTransactionTypeList implements TransactionTypeList {

    private final NavigableMap<String, String> rows = new TreeMap<>();
    private final TreeSet<String> codesWithCategories = new TreeSet<>();

    public InMemoryTransactionTypeList(List<TransactionType> types, List<String> categoryCodes) {
        types.forEach(t -> rows.put(t.code(), t.description()));
        codesWithCategories.addAll(categoryCodes);
    }

    @Override
    public SqlOutcome primingQuery() {
        return SqlOutcome.success();
    }

    @Override
    public RowCount countMatching(CursorFilter filter) {
        return new RowCount(SqlOutcome.success(), (int) rows.entrySet().stream().filter(e -> matches(e, filter)).count());
    }

    @Override
    public CursorPage readForward(String startKey, CursorFilter filter, int limit) {
        return page(rows.tailMap(startKey, true), filter, limit);
    }

    @Override
    public CursorPage readBackward(String startKey, CursorFilter filter, int limit) {
        return page(rows.headMap(startKey, false).descendingMap(), filter, limit);
    }

    @Override
    public SqlOutcome executeUpdate(TransactionType row) {
        if (!rows.containsKey(row.code())) {
            return SqlOutcome.notFound();
        }
        rows.put(row.code(), row.description());
        return SqlOutcome.success();
    }

    @Override
    public SqlOutcome executeDelete(String typeCode) {
        if (codesWithCategories.contains(typeCode)) {
            return SqlOutcome.of(SqlOutcome.DELETE_RESTRICTED);
        }
        return rows.remove(typeCode) == null ? SqlOutcome.notFound() : SqlOutcome.success();
    }

    private static CursorPage page(Map<String, String> view, CursorFilter filter, int limit) {
        List<TransactionType> out = new ArrayList<>();
        for (Map.Entry<String, String> e : view.entrySet()) {
            if (out.size() == limit) {
                return new CursorPage(SqlOutcome.success(), out, SqlOutcome.success(), SqlOutcome.success());
            }
            if (matches(e, filter)) {
                out.add(new TransactionType(e.getKey(), e.getValue()));
            }
        }
        SqlOutcome end = out.size() == limit ? SqlOutcome.success() : SqlOutcome.notFound();
        return new CursorPage(SqlOutcome.success(), out, end, SqlOutcome.success());
    }

    private static boolean matches(Map.Entry<String, String> row, CursorFilter filter) {
        boolean type = !filter.byType() || row.getKey().equals(filter.typeCode());
        boolean desc = !filter.byDescription() || like(row.getValue(), Alphanumeric.trim(filter.descriptionPattern()));
        return type && desc;
    }

    /** SQL LIKE without an escape character: % any run, _ any one character, everything else literal. */
    static boolean like(String value, String pattern) {
        StringBuilder regex = new StringBuilder();
        for (char ch : pattern.toCharArray()) {
            if (ch == '%') {
                regex.append(".*");
            } else if (ch == '_') {
                regex.append('.');
            } else {
                regex.append(Pattern.quote(String.valueOf(ch)));
            }
        }
        return Pattern.compile(regex.toString(), Pattern.DOTALL).matcher(value).matches();
    }
}

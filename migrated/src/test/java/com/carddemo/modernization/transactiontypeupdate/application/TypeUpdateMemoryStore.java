package com.carddemo.modernization.transactiontypeupdate.application;

import com.carddemo.modernization.transactiontypeupdate.domain.TypeUpdateRow;
import com.carddemo.modernization.transactiontypeupdate.domain.TypeUpdateSqlResult;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;
import java.util.NavigableMap;
import java.util.NavigableSet;
import java.util.TreeMap;
import java.util.TreeSet;

/**
 * CARDDEMO.TRANSACTION_TYPE in memory, with the outcomes Db2 gives for the statements COTRTUPC runs: +100 for a
 * missing row, -532 for a delete of a type that category rows reference. Scripted outcomes replace the next
 * statement of a kind, for SQLCODEs PostgreSQL cannot produce (-911) or failures without an SQLCODE (OQ-6-1).
 */
final class TypeUpdateMemoryStore implements TypeUpdateStore {

    enum Statement { SELECT, UPDATE, INSERT, DELETE }

    private final NavigableMap<String, String> rows = new TreeMap<>();
    private final NavigableSet<String> referenced = new TreeSet<>();
    private final NavigableSet<String> locked = new TreeSet<>();
    private final NavigableSet<String> unreadable = new TreeSet<>();
    private final NavigableSet<String> undeletable = new TreeSet<>();
    private final NavigableSet<String> deletedFirstElsewhere = new TreeSet<>();
    private final Map<Statement, Deque<TypeUpdateSqlResult>> scripted = new EnumMap<>(Statement.class);
    private final List<String> calls = new ArrayList<>();
    private int commits;

    TypeUpdateMemoryStore with(String type, String description) {
        rows.put(type, description);
        return this;
    }

    /** Another user's committed delete. */
    TypeUpdateMemoryStore deletedElsewhere(String type) {
        rows.remove(type);
        return this;
    }

    TypeUpdateMemoryStore referencedByCategories(String type) {
        referenced.add(type);
        return this;
    }

    /** Every update of this code waits for a lock and times out (SQLCODE -911). */
    TypeUpdateMemoryStore lockedForUpdate(String type) {
        locked.add(type);
        return this;
    }

    /** Every SELECT of this code fails with an SQLSTATE COTRTUPC names no SQLCODE for (OQ-6-1). */
    TypeUpdateMemoryStore unreadable(String type) {
        unreadable.add(type);
        return this;
    }

    /** Every DELETE of this code fails with an SQLSTATE COTRTUPC names no SQLCODE for (OQ-6-1). */
    TypeUpdateMemoryStore undeletable(String type) {
        undeletable.add(type);
        return this;
    }

    /** Another user deletes this code just before each of our deletes, which then finds no row (+100). */
    TypeUpdateMemoryStore deletedFirstElsewhere(String type) {
        deletedFirstElsewhere.add(type);
        return this;
    }

    TypeUpdateMemoryStore next(Statement statement, TypeUpdateSqlResult outcome) {
        scripted.computeIfAbsent(statement, s -> new ArrayDeque<>()).add(outcome);
        return this;
    }

    NavigableMap<String, String> rows() {
        return new TreeMap<>(rows);
    }

    List<String> calls() {
        return List.copyOf(calls);
    }

    int commits() {
        return commits;
    }

    @Override
    public TypeUpdateRow find(String typeCode) {
        calls.add("SELECT " + typeCode);
        TypeUpdateSqlResult s = scriptedNext(Statement.SELECT);
        if (s != null) {
            return TypeUpdateRow.without(s);
        }
        if (unreadable.contains(typeCode)) {
            return TypeUpdateRow.without(TypeUpdateSqlResult.unmapped("57014", "canceling statement due to statement timeout"));
        }
        String description = rows.get(typeCode);
        return description == null ? TypeUpdateRow.without(TypeUpdateSqlResult.notFound()) : TypeUpdateRow.found(typeCode, description);
    }

    @Override
    public TypeUpdateSqlResult saveDescription(String typeCode, String description) {
        calls.add("UPDATE " + typeCode + "=" + description);
        TypeUpdateSqlResult s = scriptedNext(Statement.UPDATE);
        if (s != null) {
            return s;
        }
        if (locked.contains(typeCode)) {
            return TypeUpdateSqlResult.failed(TypeUpdateSqlResult.LOCK_FAILED, "");
        }
        if (!rows.containsKey(typeCode)) {
            return TypeUpdateSqlResult.notFound();
        }
        rows.put(typeCode, description);
        return TypeUpdateSqlResult.ok();
    }

    @Override
    public TypeUpdateSqlResult saveNew(String typeCode, String description) {
        calls.add("INSERT " + typeCode + "=" + description);
        TypeUpdateSqlResult s = scriptedNext(Statement.INSERT);
        if (s != null) {
            return s;
        }
        if (rows.containsKey(typeCode)) {
            return TypeUpdateSqlResult.unmapped("23505", "duplicate key value violates unique constraint");
        }
        rows.put(typeCode, description);
        return TypeUpdateSqlResult.ok();
    }

    @Override
    public TypeUpdateSqlResult purge(String typeCode) {
        calls.add("DELETE " + typeCode);
        TypeUpdateSqlResult s = scriptedNext(Statement.DELETE);
        if (s != null) {
            return s;
        }
        if (deletedFirstElsewhere.contains(typeCode)) {
            rows.remove(typeCode);
        }
        if (undeletable.contains(typeCode)) {
            return TypeUpdateSqlResult.unmapped("55P03", "could not obtain lock on row");
        }
        if (referenced.contains(typeCode)) {
            return TypeUpdateSqlResult.failed(TypeUpdateSqlResult.CHILD_ROWS_EXIST, "update or delete on table violates foreign key");
        }
        return rows.remove(typeCode) == null ? TypeUpdateSqlResult.notFound() : TypeUpdateSqlResult.ok();
    }

    @Override
    public void commit() {
        commits++;
    }

    private TypeUpdateSqlResult scriptedNext(Statement statement) {
        Deque<TypeUpdateSqlResult> queue = scripted.get(statement);
        return queue == null ? null : queue.poll();
    }
}

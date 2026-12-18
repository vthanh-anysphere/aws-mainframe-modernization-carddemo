package com.carddemo.modernization.transactiontypelist.application;

import com.carddemo.modernization.transactiontypelist.domain.TypeListCount;
import com.carddemo.modernization.transactiontypelist.domain.TypeListCriteria;
import com.carddemo.modernization.transactiontypelist.domain.TypeListFetched;
import com.carddemo.modernization.transactiontypelist.domain.TypeListFilterState;
import com.carddemo.modernization.transactiontypelist.domain.TypeListSqlStatus;
import com.carddemo.modernization.transactiontypelist.domain.TypeListText;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;
import java.util.regex.Pattern;

/**
 * CARDDEMO.TRANSACTION_TYPE in memory, ordered by code (byte order, as the JDBC store's COLLATE "C"), with
 * per-statement SQLCODEs a test can script, so every error branch of COTRTLIC can be driven. Changes are kept
 * in a pending copy until {@link #syncpoint()} or {@link #commit()}.
 */
final class TypeListFakeStore implements TypeListUnitOfWork {

    final TreeMap<String, String> committed = new TreeMap<>();
    TreeMap<String, String> pending = new TreeMap<>();
    TypeListSqlStatus probeStatus = TypeListSqlStatus.OK;
    TypeListSqlStatus countStatus = TypeListSqlStatus.OK;
    TypeListSqlStatus openStatus = TypeListSqlStatus.OK;
    TypeListSqlStatus closeStatus = TypeListSqlStatus.OK;
    TypeListSqlStatus updateStatus = TypeListSqlStatus.OK;
    TypeListSqlStatus deleteStatus = TypeListSqlStatus.OK;
    /** Fail the n-th fetch (1-based) of every cursor with this status; 0 means never. */
    int failFetchAt;
    TypeListSqlStatus fetchStatus = TypeListSqlStatus.OK;
    final List<String> log = new ArrayList<>();
    int syncpoints;
    int commits;
    int rollbacks;
    boolean closed;

    TypeListFakeStore with(String code, String description) {
        committed.put(code, description);
        pending.put(code, description);
        return this;
    }

    static TypeListFakeStore ofCodes(int count) {
        TypeListFakeStore store = new TypeListFakeStore();
        for (int i = 1; i <= count; i++) {
            store.with(String.format("%02d", i), "Type " + i);
        }
        return store;
    }

    @Override
    public TypeListSqlStatus probe() {
        log.add("probe");
        return probeStatus;
    }

    @Override
    public TypeListCount countMatching(TypeListCriteria criteria) {
        log.add("count");
        if (!countStatus.isOk()) {
            return TypeListCount.failed(countStatus);
        }
        return TypeListCount.of((int) pending.entrySet().stream().filter(e -> matches(criteria, e)).count());
    }

    @Override
    public TypeListOpened openForward(TypeListCriteria criteria, String startKey) {
        log.add("openForward " + startKey);
        if (!openStatus.isOk()) {
            return TypeListOpened.failed(openStatus);
        }
        List<Map.Entry<String, String>> rows = new ArrayList<>();
        for (Map.Entry<String, String> e : pending.tailMap(startKey, true).entrySet()) {
            if (matches(criteria, e)) {
                rows.add(Map.entry(e.getKey(), e.getValue()));
            }
        }
        return new TypeListOpened(TypeListSqlStatus.OK, new Cursor(rows));
    }

    @Override
    public TypeListOpened openBackward(TypeListCriteria criteria, String startKey) {
        log.add("openBackward " + startKey);
        if (!openStatus.isOk()) {
            return TypeListOpened.failed(openStatus);
        }
        List<Map.Entry<String, String>> rows = new ArrayList<>();
        for (Map.Entry<String, String> e : pending.headMap(startKey, false).descendingMap().entrySet()) {
            if (matches(criteria, e)) {
                rows.add(Map.entry(e.getKey(), e.getValue()));
            }
        }
        return new TypeListOpened(TypeListSqlStatus.OK, new Cursor(rows));
    }

    @Override
    public TypeListSqlStatus saveDescription(String typeCode, String description) {
        log.add("update " + typeCode + " [" + description + "]");
        if (!updateStatus.isOk()) {
            return updateStatus;
        }
        if (!pending.containsKey(typeCode)) {
            return TypeListSqlStatus.NOT_FOUND;
        }
        pending.put(typeCode, description);
        return TypeListSqlStatus.OK;
    }

    @Override
    public TypeListSqlStatus discard(String typeCode) {
        log.add("delete " + typeCode);
        if (!deleteStatus.isOk()) {
            return deleteStatus;
        }
        return pending.remove(typeCode) == null ? TypeListSqlStatus.NOT_FOUND : TypeListSqlStatus.OK;
    }

    @Override
    public void syncpoint() {
        log.add("syncpoint");
        syncpoints++;
        committed.clear();
        committed.putAll(pending);
    }

    @Override
    public void commit() {
        commits++;
        committed.clear();
        committed.putAll(pending);
    }

    @Override
    public void rollback() {
        rollbacks++;
        pending = new TreeMap<>(committed);
    }

    @Override
    public void close() {
        closed = true;
    }

    private static boolean matches(TypeListCriteria c, Map.Entry<String, String> e) {
        boolean type = c.typeFlag() != TypeListFilterState.VALID || e.getKey().equals(c.typeCdFilter());
        boolean desc = c.descFlag() != TypeListFilterState.VALID || like(e.getValue(), TypeListText.trim(c.descFilter()));
        return type && desc;
    }

    private static boolean like(String value, String pattern) {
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

    private final class Cursor implements TypeListCursor {
        private final List<Map.Entry<String, String>> rows;
        private int next;
        private int fetches;

        Cursor(List<Map.Entry<String, String>> rows) {
            this.rows = rows;
        }

        @Override
        public TypeListFetched fetch() {
            fetches++;
            if (failFetchAt == fetches) {
                return TypeListFetched.failed(fetchStatus);
            }
            if (next >= rows.size()) {
                return TypeListFetched.failed(TypeListSqlStatus.NOT_FOUND);
            }
            Map.Entry<String, String> e = rows.get(next++);
            return TypeListFetched.row(e.getKey(), e.getValue());
        }

        @Override
        public TypeListSqlStatus close() {
            log.add("close");
            return closeStatus;
        }
    }
}

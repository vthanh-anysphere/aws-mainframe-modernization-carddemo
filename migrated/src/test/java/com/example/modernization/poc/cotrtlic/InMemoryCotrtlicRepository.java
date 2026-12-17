package com.example.modernization.poc.cotrtlic;

import com.example.modernization.poc.common.SqlCode;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;
import java.util.regex.Pattern;

/**
 * Fake of {@link CotrtlicRepository}: a sorted map in byte order (like COLLATE "C"), a set of type
 * codes still referenced by categories (DELETE gives -532) and injectable SQLCODEs.
 */
class InMemoryCotrtlicRepository implements CotrtlicRepository {

    final TreeMap<String, String> types = new TreeMap<>();
    final Set<String> referencedByCategories = new HashSet<>();
    final List<String> calls = new ArrayList<>();

    int primingSqlcode = SqlCode.OK;
    Integer countSqlcode;
    int forwardOpenSqlcode = SqlCode.OK;
    int forwardFailAtFetch = -1;
    int forwardFailSqlcode;
    int forwardCloseSqlcode = SqlCode.OK;
    Integer updateSqlcode;
    Integer deleteSqlcode;

    InMemoryCotrtlicRepository with(String code, String description) {
        types.put(code, description);
        return this;
    }

    static InMemoryCotrtlicRepository seeded() {
        return new InMemoryCotrtlicRepository()
                .with("01", "PURCHASE").with("02", "PAYMENT").with("03", "CREDIT")
                .with("04", "AUTHORIZATION").with("05", "REFUND").with("06", "REVERAL")
                .with("07", "ADJUSTMENT");
    }

    static InMemoryCotrtlicRepository numbered(int n) {
        InMemoryCotrtlicRepository r = new InMemoryCotrtlicRepository();
        for (int i = 1; i <= n; i++) {
            String code = String.format("%02d", i);
            r.with(code, "TYPE " + code);
        }
        return r;
    }

    @Override
    public int primingQuery() {
        calls.add("PRIMING");
        return primingSqlcode;
    }

    @Override
    public CountResult countWithFilters(Filters f) {
        calls.add("COUNT");
        if (countSqlcode != null) {
            return new CountResult(countSqlcode, 0);
        }
        return new CountResult(SqlCode.OK, types.entrySet().stream().filter(e -> matches(e, f)).count());
    }

    @Override
    public CursorResult readForward(String startKey, Filters f, int maxRows) {
        calls.add("FORWARD " + startKey);
        if (forwardOpenSqlcode != 0) {
            return CursorResult.openFailed(forwardOpenSqlcode);
        }
        List<TypeRow> rows = new ArrayList<>();
        for (Map.Entry<String, String> e : types.tailMap(startKey, true).entrySet()) {
            if (matches(e, f)) {
                rows.add(new TypeRow(e.getKey(), e.getValue()));
            }
        }
        return cursor(rows, maxRows, forwardFailAtFetch, forwardFailSqlcode, forwardCloseSqlcode);
    }

    @Override
    public CursorResult readBackward(String startKey, Filters f, int maxRows) {
        calls.add("BACKWARD " + startKey);
        List<TypeRow> rows = new ArrayList<>();
        for (Map.Entry<String, String> e : types.headMap(startKey, false).descendingMap().entrySet()) {
            if (matches(e, f)) {
                rows.add(new TypeRow(e.getKey(), e.getValue()));
            }
        }
        return cursor(rows, maxRows, -1, 0, SqlCode.OK);
    }

    @Override
    public int updateDescription(String trType, String description) {
        calls.add("UPDATE " + trType);
        if (updateSqlcode != null) {
            return updateSqlcode;
        }
        if (!types.containsKey(trType)) {
            return SqlCode.NOT_FOUND;
        }
        types.put(trType, description);
        return SqlCode.OK;
    }

    @Override
    public int delete(String trType) {
        calls.add("DELETE " + trType);
        if (deleteSqlcode != null) {
            return deleteSqlcode;
        }
        if (referencedByCategories.contains(trType)) {
            return SqlCode.FK_RESTRICT;
        }
        return types.remove(trType) == null ? SqlCode.NOT_FOUND : SqlCode.OK;
    }

    private static CursorResult cursor(List<TypeRow> all, int maxRows, int failAt, int failCode, int close) {
        if (failAt >= 0 && failAt < Math.min(all.size(), maxRows)) {
            return new CursorResult(SqlCode.OK, List.copyOf(all.subList(0, failAt)), failCode, close);
        }
        if (all.size() >= maxRows) {
            return new CursorResult(SqlCode.OK, List.copyOf(all.subList(0, maxRows)), SqlCode.OK, close);
        }
        return new CursorResult(SqlCode.OK, List.copyOf(all), SqlCode.NOT_FOUND, close);
    }

    private static boolean matches(Map.Entry<String, String> e, Filters f) {
        if ("1".equals(f.typeFlag()) && !e.getKey().equals(f.typeCdFilter())) {
            return false;
        }
        return !"1".equals(f.descFlag()) || like(e.getValue(), f.typeDescFilter().strip());
    }

    private static boolean like(String value, String pattern) {
        StringBuilder re = new StringBuilder();
        for (char c : pattern.toCharArray()) {
            re.append(switch (c) {
                case '%' -> ".*";
                case '_' -> ".";
                default -> Pattern.quote(String.valueOf(c));
            });
        }
        return Pattern.compile(re.toString(), Pattern.DOTALL).matcher(value).matches();
    }
}

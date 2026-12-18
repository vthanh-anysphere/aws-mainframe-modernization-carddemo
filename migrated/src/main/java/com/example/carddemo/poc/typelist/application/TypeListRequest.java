package com.example.carddemo.poc.typelist.application;

import com.example.carddemo.poc.typelist.domain.AttentionKey;
import com.example.carddemo.poc.typelist.domain.ListScreenInput;
import com.example.carddemo.poc.typelist.domain.ListState;
import com.example.carddemo.poc.typelist.domain.SessionArea;
import java.time.LocalDateTime;

/**
 * One CTLI task: EIBCALEN, the two COMMAREA parts as received (the adapter decodes them; with EIBCALEN 0 their
 * content is ignored), EIBAID, the map fields as RECEIVE MAP would return them, and FUNCTION CURRENT-DATE.
 */
public record TypeListRequest(int commareaLength, SessionArea session, ListState state, AttentionKey key,
                              ListScreenInput screen, LocalDateTime now) {
}

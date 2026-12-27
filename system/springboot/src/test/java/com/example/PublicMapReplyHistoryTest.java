package com.example;

import com.example.service.PublicMapReplyHistory;
import org.junit.jupiter.api.Test;
import java.util.*;
import static org.junit.jupiter.api.Assertions.*;

class PublicMapReplyHistoryTest {
    static Map<String, Object> event(long id, String role, String action, String note) {
        return Map.of("id", id, "operatorRole", role, "actionType", action, "note", note,
                "createdAt", "2026-12-27 10:00", "newStatus", "UNDER_REVIEW", "operatorId", 99);
    }
    static List<Long> ids(List<Map<String, Object>> replies) {
        return replies.stream().map(row -> ((Number)row.get("id")).longValue()).toList();
    }
    @Test void legacySnapshotKeepsActualAuthorAndDoesNotExposePrivateReplies() {
        var replies = PublicMapReplyHistory.build(List.of(
                event(1,"USER","REPLY","Private resident text"),
                event(2,"STAFF","STATUS","Traffic reviewed"),
                event(3,"ADMIN","MAP_DETAILS_APPROVE","Traffic reviewed"),
                event(4,"ADMIN","STATUS","Private admin response"),
                event(5,"STAFF","ASSIGN","Internal assignment"),
                event(6,"STAFF","MAP_REPLY_PUBLISH","4"),
                event(7,"ADMIN","MAP_REPLY_PUBLISH","999")));
        assertEquals(List.of(2L), ids(replies));
        assertEquals("STAFF", replies.get(0).get("role"));
        assertFalse(replies.get(0).containsKey("operatorId"));
    }
    @Test void timelineAccumulatesBothRolesInOriginalOrderAndDeduplicates() {
        var replies = PublicMapReplyHistory.build(List.of(
                event(9,"ADMIN","MAP_REPLY_PUBLISH","2"),
                event(8,"ADMIN","MAP_REPLY_PUBLISH","4"),
                event(7,"ADMIN","MAP_REPLY_PUBLISH","2"),
                event(6,"ADMIN","MAP_DETAILS_APPROVE",""),
                event(4,"ADMIN","APPROVE","Diversion approved"),
                event(2,"STAFF","STATUS","Investigating")));
        assertEquals(List.of(2L,4L), ids(replies));
        assertEquals(List.of("STAFF","ADMIN"), replies.stream().map(r->r.get("role")).toList());
    }
    @Test void individualHideAndConsentWithdrawalDoNotReviveOldResponses() {
        var source = new ArrayList<>(List.of(
                event(2,"STAFF","STATUS","First"),
                event(3,"ADMIN","MAP_DETAILS_APPROVE","First"),
                event(4,"ADMIN","STATUS","Second"),
                event(5,"ADMIN","MAP_REPLY_PUBLISH","4"),
                event(6,"ADMIN","MAP_REPLY_HIDE","2")));
        assertEquals(List.of(4L),ids(PublicMapReplyHistory.build(source)));
        source.add(event(7,"USER","MAP_DETAILS_HIDE",""));
        source.add(event(8,"USER","MAP_DETAILS_REQUEST",""));
        source.add(event(9,"ADMIN","MAP_DETAILS_APPROVE",""));
        assertTrue(PublicMapReplyHistory.build(source).isEmpty());
        source.add(event(10,"ADMIN","MAP_REPLY_PUBLISH","2"));
        assertEquals(List.of(2L),ids(PublicMapReplyHistory.build(source)));
    }
    @Test void unmatchedLegacySnapshotDoesNotInventAuthor() {
        var replies = PublicMapReplyHistory.build(List.of(
                event(3,"ADMIN","MAP_DETAILS_APPROVE","Old response"),
                event(4,"ADMIN","MAP_DETAILS_APPROVE","Old response")));
        assertEquals(List.of(3L),ids(replies));
        assertEquals("OFFICIAL",replies.get(0).get("role"));
    }
}

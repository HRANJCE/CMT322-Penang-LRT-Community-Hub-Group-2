package com.example.service;

import java.util.*;

/**
 * Reconstruct the public conversation from explicit administrator decisions.
 * Internal replies are candidates only, never returned until published. Prior
 * single-reply snapshots are migrated logically, with no database alteration.
 */
public final class PublicMapReplyHistory {
    private PublicMapReplyHistory() {}

    private static final Set<String> REPLY_ACTIONS = Set.of("STATUS", "REQUEST_APPROVAL", "APPROVE", "REJECT", "REPLY");
    private static final Set<String> OFFICIAL_ROLES = Set.of("ADMIN", "STAFF");

    private static String text(Object value) { return value == null ? "" : String.valueOf(value); }
    private static long id(Map<String, Object> row) {
        Object raw = row.get("id");
        return raw instanceof Number n ? n.longValue() : Long.parseLong(text(raw));
    }

    public static boolean isOfficialReply(Map<String, Object> row) {
        return OFFICIAL_ROLES.contains(text(row.get("operatorRole")))
                && REPLY_ACTIONS.contains(text(row.get("actionType")))
                && !text(row.get("note")).isBlank();
    }

    private static Map<String, Object> publicReply(Map<String, Object> row, String role) {
        // Deliberate allowlist: no user, account, operator ID, internal action, or private metadata.
        Map<String, Object> reply = new LinkedHashMap<>();
        reply.put("id", id(row));
        reply.put("role", role);
        reply.put("text", text(row.get("note")));
        reply.put("createdAt", text(row.get("createdAt")));
        reply.put("status", text(row.get("newStatus")));
        return reply;
    }

    public static List<Map<String, Object>> build(List<Map<String, Object>> source) {
        List<Map<String, Object>> ordered = new ArrayList<>(source);
        ordered.sort(Comparator.comparingLong(PublicMapReplyHistory::id));
        Map<Long, Map<String, Object>> candidates = new HashMap<>();
        Map<String, Long> latestMatchingText = new HashMap<>();
        Map<String, Long> legacySnapshots = new HashMap<>();
        Map<Long, Map<String, Object>> published = new TreeMap<>();
        for (Map<String, Object> event : ordered) {
            long eventId = id(event);
            String role = text(event.get("operatorRole"));
            String action = text(event.get("actionType"));
            String note = text(event.get("note")).trim();
            if (isOfficialReply(event)) {
                candidates.put(eventId, event);
                latestMatchingText.put(note, eventId);
                continue;
            }
            if (("MAP_DETAILS_HIDE".equals(action) || "MAP_DETAILS_REQUEST".equals(action))
                    && Set.of("ADMIN", "USER").contains(role)) {
                // A new consent cycle must not revive previously withdrawn responses.
                published.clear();
                legacySnapshots.clear();
                continue;
            }
            if (!"ADMIN".equals(role)) continue;
            if ("MAP_DETAILS_APPROVE".equals(action) && !note.isBlank()) {
                Long matched = latestMatchingText.get(note);
                if (matched != null) {
                    Map<String, Object> original = candidates.get(matched);
                    published.put(matched, publicReply(original, text(original.get("operatorRole"))));
                } else {
                    // Very old records may have a staff_reply field but no matching history.
                    // Keep the explicitly approved text, without inventing an author role.
                    Long existing = legacySnapshots.putIfAbsent(note, eventId);
                    if (existing == null) published.put(eventId, publicReply(event, "OFFICIAL"));
                    else if (!published.containsKey(existing)) {
                        Map<String, Object> restored = publicReply(event, "OFFICIAL");
                        restored.put("id", existing);
                        published.put(existing, restored);
                    }
                }
            } else if ("MAP_REPLY_PUBLISH".equals(action) || "MAP_REPLY_HIDE".equals(action)) {
                long target;
                try { target = Long.parseLong(note); } catch (NumberFormatException ignored) { continue; }
                if ("MAP_REPLY_HIDE".equals(action)) published.remove(target);
                else if (candidates.containsKey(target)) {
                    Map<String, Object> original = candidates.get(target);
                    published.put(target, publicReply(original, text(original.get("operatorRole"))));
                }
            }
        }
        return List.copyOf(published.values());
    }
}

package com.atakmap.android.chattimefix.plugin;

import android.os.Bundle;

import com.atakmap.android.chat.ChatDatabase;

import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;

/** Finds and removes chat rows whose sort time lies in the future. */
public final class FutureMessageScanner {

    /** One chat row that sorts as if it were sent in the future. */
    public static final class Finding {
        public final String messageId;
        public final String conversationName;
        public final String senderCallsign;
        public final String message;
        public final Long receiveTime;
        public final Long sentTime;
        public final long effectiveTime;

        Finding(Bundle row, String conversationId, long effectiveTime) {
            this.messageId = row.getString("messageId");
            String name = row.getString("conversationName");
            this.conversationName = name != null ? name : conversationId;
            this.senderCallsign = row.getString("senderCallsign");
            this.message = row.getString("message");
            this.receiveTime = ChatTime.toMillis(row.get("receiveTime"));
            this.sentTime = ChatTime.toMillis(row.get("sentTime"));
            this.effectiveTime = effectiveTime;
        }
    }

    private final ChatDatabase db;

    public FutureMessageScanner(ChatDatabase db) {
        this.db = db;
    }

    public List<Finding> scan(long nowMs, long toleranceMs) {
        List<Finding> found = new ArrayList<>();
        for (String conversationId : conversations()) {
            List<Bundle> rows = db.getHistory(conversationId, -1, false);
            if (rows == null) {
                continue;
            }
            for (Bundle row : rows) {
                Long effective = ChatTime.effectiveTime(
                        ChatTime.toMillis(row.get("receiveTime")),
                        ChatTime.toMillis(row.get("sentTime")));
                if (ChatTime.isFuture(effective, nowMs, toleranceMs)
                        && row.getString("messageId") != null) {
                    found.add(new Finding(row, conversationId, effective));
                }
            }
        }
        return found;
    }

    /**
     * True when any conversation has a future message. getHistory sorts newest first by the
     * same effective time, so reading the first row of each conversation is enough.
     */
    public boolean hasAny(long nowMs, long toleranceMs) {
        for (String conversationId : conversations()) {
            List<Bundle> rows = db.getHistory(conversationId, 1, false);
            if (rows == null || rows.isEmpty()) {
                continue;
            }
            Bundle row = rows.get(0);
            Long effective = ChatTime.effectiveTime(
                    ChatTime.toMillis(row.get("receiveTime")),
                    ChatTime.toMillis(row.get("sentTime")));
            if (ChatTime.isFuture(effective, nowMs, toleranceMs)) {
                return true;
            }
        }
        return false;
    }

    private Set<String> conversations() {
        Set<String> conversations = new LinkedHashSet<>();
        addAll(conversations, db.getAvailableConversations());
        addAll(conversations, db.getPersistedConversationIds());
        return conversations;
    }

    /** Removes the given rows; returns how many deletions ChatDatabase reported as successful. */
    public int remove(List<Finding> findings) {
        int removed = 0;
        for (Finding f : findings) {
            if (db.removeChatMessage(f.messageId)) {
                removed++;
            }
        }
        return removed;
    }

    private static void addAll(Set<String> into, List<String> ids) {
        if (ids == null) {
            return;
        }
        for (String id : ids) {
            if (id != null) {
                into.add(id);
            }
        }
    }
}

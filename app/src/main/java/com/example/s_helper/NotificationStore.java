package com.example.s_helper;

import android.content.Context;
import android.content.SharedPreferences;
import android.util.Log;

import com.google.firebase.auth.FirebaseAuth;
import com.google.firebase.firestore.CollectionReference;
import com.google.firebase.firestore.DocumentSnapshot;
import com.google.firebase.firestore.FirebaseFirestore;
import com.google.firebase.firestore.ListenerRegistration;
import com.google.firebase.firestore.MetadataChanges;
import com.google.firebase.firestore.SetOptions;

import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.Iterator;
import java.util.LinkedHashMap;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.UUID;

/**
 * Account-isolated notification history. New events and read acknowledgements
 * are durably queued locally before any Android notification is posted.
 * Firestore merge writes never overwrite read=true with read=false.
 */
public final class NotificationStore {
    private static final String TAG = "NotificationStore";
    private static final String PREF_NAME = "NotificationCloudV1";
    public static final String KEY = "notifications";
    public static final String SYNC_STATUS = "notificationSyncStatus";
    public static final String CONNECTING = "connecting", SYNCED = "synced",
            PENDING = "pending", ERROR = "error";
    private static final String OUTBOX = "notificationOutbox";
    private static final String SNAPSHOT = "hasServerSnapshot";
    private static final String SERVER_CURRENT = "serverSnapshotCurrent";
    private static Context app;
    private static String activeUid;
    private static ListenerRegistration registration;
    private static boolean started;
    // Tracks only writes attempted by this process; outbox survives restarts.
    private static final Map<String, String> inFlight = new HashMap<>();
    private NotificationStore() {}

    public static SharedPreferences preferences(Context context) {
        return AssignmentStore.userPreferences(context, PREF_NAME);
    }

    private static SharedPreferences preferences(Context context, String owner) {
        return context.getSharedPreferences(PREF_NAME + "_uid_" + owner, Context.MODE_PRIVATE);
    }

    private static CollectionReference collection(String owner) {
        return FirebaseFirestore.getInstance().collection("users").document(owner)
                .collection("notifications");
    }

    public static boolean hasSnapshot(Context context) {
        return AssignmentStore.uid() != null && preferences(context).getBoolean(SNAPSHOT, false);
    }
    public static String syncStatus(Context context) {
        return preferences(context).getString(SYNC_STATUS, CONNECTING);
    }
    public static boolean hasPending(Context context) {
        if (AssignmentStore.uid() == null) return false;
        try { return readOutbox(preferences(context)).length() > 0; }
        catch (JSONException e) { return true; }
    }

    // All call sites are activities or BroadcastReceiver main-thread callbacks.
    public static synchronized void start(Context context) {
        if (!started) {
            app = context.getApplicationContext();
            started = true;
            FirebaseAuth.getInstance().addAuthStateListener(auth -> followAccount());
        }
        followAccount();
    }

    private static synchronized void followAccount() {
        String owner = AssignmentStore.uid();
        if (!Objects.equals(owner, activeUid)) {
            if (registration != null) registration.remove();
            registration = null;
            activeUid = owner;
            inFlight.clear();
        }
        if (owner == null) return;
        SharedPreferences prefs = preferences(app, owner);
        if (registration == null) {
            prefs.edit().putString(SYNC_STATUS, CONNECTING).putBoolean(SERVER_CURRENT, false).apply();
            registration = collection(owner).addSnapshotListener(MetadataChanges.INCLUDE,
                    (snapshot, error) -> {
                        synchronized (NotificationStore.class) {
                            if (!AssignmentStore.isCurrent(owner) || !Objects.equals(activeUid, owner)) return;
                            if (error != null) {
                                Log.e(TAG, "Notification listener failed", error);
                                prefs.edit().putString(SYNC_STATUS, ERROR).putBoolean(SERVER_CURRENT, false).apply();
                                if (registration != null) registration.remove();
                                registration = null;
                                return;
                            }
                            if (snapshot == null) return;
                            try {
                                boolean server = !snapshot.getMetadata().isFromCache()
                                        && !snapshot.getMetadata().hasPendingWrites();
                                LinkedHashMap<String, JSONObject> previous = readRecords(prefs);
                                LinkedHashMap<String, JSONObject> incoming = server
                                        ? new LinkedHashMap<>() : new LinkedHashMap<>(previous);
                                for (DocumentSnapshot doc : snapshot.getDocuments()) {
                                    JSONObject row = fromDocument(doc);
                                    if (row == null) continue; // e.g. a read-only placeholder
                                    JSONObject old = previous.get(doc.getId());
                                    if (old != null && old.optBoolean("read")) row.put("read", true);
                                    incoming.put(doc.getId(), row);
                                }
                                JSONObject pending = readOutbox(prefs);
                                overlayPending(incoming, previous, pending);
                                SharedPreferences.Editor edit = prefs.edit()
                                        .putString(KEY, serialize(incoming))
                                        .putBoolean(SERVER_CURRENT, server)
                                        .putString(SYNC_STATUS, pending.length() != 0 ? PENDING
                                                : server ? SYNCED : CONNECTING);
                                if (server) edit.putBoolean(SNAPSHOT, true);
                                edit.apply();
                            } catch (JSONException | RuntimeException e) {
                                Log.e(TAG, "Unable to cache notifications", e);
                                prefs.edit().putString(SYNC_STATUS, ERROR).apply();
                            }
                        }
                    });
        }
        flush(owner);
    }

    // Stable document IDs: same assignment/deadline, academic event or
    // identical overdue set is the same event across all devices.
    public static String eventId(String key) {
        try {
            byte[] bytes = MessageDigest.getInstance("SHA-256")
                    .digest(key.getBytes(StandardCharsets.UTF_8));
            StringBuilder id = new StringBuilder("n_");
            for (byte b : bytes) id.append(String.format(Locale.ROOT, "%02x", b & 0xff));
            return id.toString();
        } catch (java.security.NoSuchAlgorithmException impossible) {
            throw new IllegalStateException("SHA-256 unavailable", impossible);
        }
    }

    /** Compatibility for generic notifications; designated reminders use saveEvent. */
    public static String saveNotification(Context context, String title, String message,
                                          String assignmentId, boolean overdue) {
        return saveEvent(context, AssignmentStore.uid(), "generic|" + UUID.randomUUID(),
                title, message, assignmentId, overdue, System.currentTimeMillis());
    }

    public static synchronized String saveEvent(Context context, String owner, String eventKey,
            String title, String message, String assignmentId, boolean overdue, long eventTime) {
        if (!AssignmentStore.isCurrent(owner) || eventKey == null || eventKey.isEmpty()
                || title == null || title.trim().isEmpty() || message == null || eventTime <= 0) return null;
        start(context);
        if (!AssignmentStore.isCurrent(owner)) return null;
        String id = eventId(eventKey);
        SharedPreferences prefs = preferences(context, owner);
        try {
            LinkedHashMap<String, JSONObject> records = readRecords(prefs);
            if (records.containsKey(id)) return id;
            JSONObject fields = new JSONObject();
            fields.put("title", title).put("message", message)
                    .put("assignmentId", assignmentId == null ? "" : assignmentId)
                    .put("timestamp", eventTime).put("overdue", overdue);
            // Creation deliberately omits read. Missing read field = unread;
            // any previously saved read=true on another device must survive.
            JSONObject row = new JSONObject(fields.toString()).put("id", id).put("read", false);
            records.put(id, row);
            JSONObject pending = readOutbox(prefs);
            enqueue(pending, id, fields);
            if (!AssignmentStore.isCurrent(owner) || !persist(prefs, records, pending)) return null;
            flush(owner);
            return id;
        } catch (JSONException | RuntimeException e) {
            Log.e(TAG, "Unable to save notification event", e);
            return null;
        }
    }

    private static boolean persist(SharedPreferences prefs, Map<String, JSONObject> records,
                                   JSONObject pending) {
        // One committed edit keeps the visible history and upload queue together.
        return prefs.edit().putString(KEY, serialize(records))
                .putString(OUTBOX, pending.toString()).putString(SYNC_STATUS, PENDING).commit();
    }

    private static JSONObject readOutbox(SharedPreferences prefs) throws JSONException {
        return new JSONObject(prefs.getString(OUTBOX, "{}"));
    }

    private static LinkedHashMap<String, JSONObject> readRecords(SharedPreferences prefs) throws JSONException {
        LinkedHashMap<String, JSONObject> records = new LinkedHashMap<>();
        JSONArray array = new JSONArray(prefs.getString(KEY, "[]"));
        for (int i = 0; i < array.length(); i++) {
            JSONObject row = array.getJSONObject(i);
            if (!row.optString("id").isEmpty()) records.put(row.getString("id"), row);
        }
        return records;
    }
    private static String serialize(Map<String, JSONObject> records) {
        JSONArray array = new JSONArray();
        for (JSONObject record : records.values()) array.put(record);
        return array.toString();
    }

    private static void enqueue(JSONObject pending, String id, JSONObject changes) throws JSONException {
        JSONObject operation = pending.optJSONObject(id);
        JSONObject fields = operation == null ? new JSONObject() : operation.getJSONObject("fields");
        Iterator<String> keys = changes.keys();
        while (keys.hasNext()) {
            String key = keys.next();
            fields.put(key, changes.get(key));
        }
        pending.put(id, new JSONObject().put("version", UUID.randomUUID().toString()).put("fields", fields));
    }

    private static void overlayPending(Map<String, JSONObject> records, Map<String, JSONObject> previous,
                                       JSONObject pending) throws JSONException {
        Iterator<String> ids = pending.keys();
        while (ids.hasNext()) {
            String id = ids.next();
            JSONObject fields = pending.getJSONObject(id).getJSONObject("fields");
            JSONObject row = records.get(id);
            if (row == null) row = previous.get(id);
            if (row == null) {
                if (!fields.has("title")) continue;
                row = new JSONObject().put("id", id).put("read", false);
            }
            Iterator<String> keys = fields.keys();
            while (keys.hasNext()) {
                String key = keys.next();
                // A creation operation may not overwrite an already-read flag.
                if (!"read".equals(key) || fields.optBoolean("read")) row.put(key, fields.get(key));
            }
            records.put(id, row);
        }
    }

    private static JSONObject fromDocument(DocumentSnapshot doc) throws JSONException {
        Object title = doc.get("title"), message = doc.get("message"), timestamp = doc.get("timestamp");
        if (!(title instanceof String) || ((String) title).trim().isEmpty()
                || !(message instanceof String) || !(timestamp instanceof Number)) return null;
        Object assignment = doc.get("assignmentId");
        return new JSONObject().put("id", doc.getId()).put("title", title)
                .put("message", message).put("assignmentId", assignment instanceof String ? assignment : "")
                .put("timestamp", ((Number) timestamp).longValue())
                .put("overdue", Boolean.TRUE.equals(doc.get("overdue")))
                .put("read", Boolean.TRUE.equals(doc.get("read")));
    }

    private static void flush(String owner) {
        if (app == null || !AssignmentStore.isCurrent(owner)) return;
        SharedPreferences prefs = preferences(app, owner);
        try {
            JSONObject pending = readOutbox(prefs);
            Iterator<String> ids = pending.keys();
            while (ids.hasNext()) {
                String id = ids.next();
                if (!AssignmentStore.isCurrent(owner)) return;
                String flightKey = owner + "/" + id;
                if (inFlight.containsKey(flightKey)) continue;
                JSONObject entry = pending.getJSONObject(id);
                String version = entry.getString("version");
                JSONObject fields = entry.getJSONObject("fields");
                Map<String, Object> write = new HashMap<>();
                Iterator<String> keys = fields.keys();
                while (keys.hasNext()) {
                    String key = keys.next();
                    write.put(key, fields.get(key));
                }
                inFlight.put(flightKey, version);
                try {
                collection(owner).document(id).set(write, SetOptions.merge()).addOnCompleteListener(task -> {
                    synchronized (NotificationStore.class) {
                        if (version.equals(inFlight.get(flightKey))) inFlight.remove(flightKey);
                        // Use the captured UID even if the active account has changed.
                        // Never upload a different user's pending events.
                        if (!task.isSuccessful()) {
                            Log.e(TAG, "Notification write not acknowledged; retained for retry", task.getException());
                            prefs.edit().putString(SYNC_STATUS, ERROR).apply();
                            return;
                        }
                        try {
                            JSONObject rest = readOutbox(prefs);
                            JSONObject current = rest.optJSONObject(id);
                            if (current != null && version.equals(current.optString("version"))) {
                                rest.remove(id);
                                boolean saved = prefs.edit().putString(OUTBOX, rest.toString())
                                        .putString(SYNC_STATUS, rest.length() > 0 ? PENDING
                                                : prefs.getBoolean(SERVER_CURRENT, false) ? SYNCED : CONNECTING).commit();
                                if (!saved) {
                                    Log.e(TAG, "Unable to acknowledge local notification queue");
                                    return;
                                }
                            }
                            // A read acknowledgement may have been added while the creation
                            // write was in flight. Send that newer version after the first ack.
                            if (AssignmentStore.isCurrent(owner)) flush(owner);
                        } catch (JSONException | RuntimeException e) {
                            Log.e(TAG, "Unable to acknowledge notification queue", e);
                        }
                    }
                });
                } catch (RuntimeException e) {
                    inFlight.remove(flightKey);
                    throw e;
                }
            }
        } catch (JSONException | RuntimeException e) {
            Log.e(TAG, "Unable to queue notifications for cloud sync", e);
            prefs.edit().putString(SYNC_STATUS, ERROR).apply();
        }
    }

    private static NotificationClass toNotification(JSONObject row) {
        return new NotificationClass(row.optString("id"), row.optString("title"),
                row.optString("message"), row.optString("assignmentId"),
                row.optLong("timestamp"), row.optBoolean("overdue"), row.optBoolean("read"));
    }

    public static synchronized NotificationClass findNotification(Context context, String id) {
        if (AssignmentStore.uid() == null || id == null) return null;
        try {
            JSONObject row = readRecords(preferences(context)).get(id);
            return row == null ? null : toNotification(row);
        } catch (JSONException e) { Log.e(TAG, "Unable to find notification", e); return null; }
    }

    public static synchronized ArrayList<NotificationClass> getNotifications(Context context) {
        ArrayList<NotificationClass> result = new ArrayList<>();
        if (AssignmentStore.uid() == null) return result;
        try {
            for (JSONObject row : readRecords(preferences(context)).values()) result.add(toNotification(row));
            Collections.sort(result, (a, b) -> {
                int cmp = Long.compare(b.timestamp, a.timestamp);
                return cmp != 0 ? cmp : a.id.compareTo(b.id);
            });
            // Preserve existing design: show only the newest aggregate overdue
            // summary. Keep earlier cloud records for system-notification links.
            boolean seenOverdue = false;
            Iterator<NotificationClass> it = result.iterator();
            while (it.hasNext()) {
                NotificationClass item = it.next();
                if (item.overdue) {
                    if (seenOverdue) it.remove();
                    else seenOverdue = true;
                }
            }
        } catch (JSONException e) { Log.e(TAG, "Unable to read notification history", e); }
        return result;
    }

    public static int getUnreadCount(Context context) {
        int count = 0;
        for (NotificationClass row : getNotifications(context)) if (!row.read) count++;
        return count;
    }

    public static boolean markAsRead(Context context, String id) {
        if (id == null || id.isEmpty()) return false;
        return markRead(context, id);
    }
    public static boolean markAllAsRead(Context context) {
        return markRead(context, null);
    }
    private static synchronized boolean markRead(Context context, String onlyId) {
        String owner = AssignmentStore.uid();
        if (owner == null) return false;
        start(context);
        if (!AssignmentStore.isCurrent(owner)) return false;
        SharedPreferences prefs = preferences(context, owner);
        try {
            LinkedHashMap<String, JSONObject> records = readRecords(prefs);
            if (onlyId != null && !records.containsKey(onlyId)) return false;
            JSONObject pending = readOutbox(prefs);
            boolean changed = false;
            for (JSONObject row : records.values()) {
                String id = row.getString("id");
                if (onlyId != null && !onlyId.equals(id)) continue;
                if (row.optBoolean("read")) continue;
                row.put("read", true);
                enqueue(pending, id, new JSONObject().put("read", true));
                changed = true;
            }
            if (!changed) return true;
            if (!AssignmentStore.isCurrent(owner) || !persist(prefs, records, pending)) return false;
            flush(owner);
            return true;
        } catch (JSONException | RuntimeException e) {
            Log.e(TAG, "Unable to mark notifications as read", e);
            return false;
        }
    }
}

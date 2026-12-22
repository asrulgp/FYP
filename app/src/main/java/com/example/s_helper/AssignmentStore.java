package com.example.s_helper;

import android.app.NotificationManager;
import android.content.Context;
import android.content.SharedPreferences;
import android.util.Log;

import com.google.android.gms.tasks.Task;
import com.google.android.gms.tasks.Tasks;
import com.google.firebase.auth.FirebaseAuth;
import com.google.firebase.auth.FirebaseUser;
import com.google.firebase.firestore.CollectionReference;
import com.google.firebase.firestore.DocumentReference;
import com.google.firebase.firestore.DocumentSnapshot;
import com.google.firebase.firestore.FirebaseFirestore;
import com.google.firebase.firestore.FirebaseFirestoreException;
import com.google.firebase.firestore.ListenerRegistration;
import com.google.firebase.firestore.MetadataChanges;
import com.google.firebase.firestore.FieldValue;

import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Objects;
import java.util.Set;

/**
 * Firestore is the source of truth for assignments. Only server-confirmed
 * records are mirrored into private, per-user preferences for offline display
 * and AlarmManager. The old shared "AssignmentData" file is never imported.
 *
 * Call start from foreground activities (main thread). The singleton listener
 * stays active for the lifetime of the app process and follows FirebaseAuth.
 */
public final class AssignmentStore {
    public static final String KEY = "assignments";
    public static final String SYNC_STATUS = "syncStatus";
    public static final String SYNCED = "synced";
    public static final String CONNECTING = "connecting";
    public static final String ERROR = "error";

    private static final String PREF = "AssignmentDataV2";
    private static Context app;
    private static ListenerRegistration registration;
    private static String activeUid;
    private static boolean started;
    private static boolean firstAccount = true;

    private AssignmentStore() {}

    public static String uid() {
        FirebaseUser user = FirebaseAuth.getInstance().getCurrentUser();
        return user == null ? null : user.getUid();
    }

    public static boolean isCurrent(String ownerUid) {
        return ownerUid != null && ownerUid.equals(uid());
    }

    // All account-specific local files use a new prefix, never the legacy file.
    public static SharedPreferences userPreferences(Context context, String base) {
        return userPreferences(context, base, uid());
    }

    private static SharedPreferences userPreferences(Context context, String base, String owner) {
        return context.getSharedPreferences(base + "_uid_" +
                (owner == null ? "signed_out" : owner), Context.MODE_PRIVATE);
    }

    public static SharedPreferences preferences(Context context) {
        return userPreferences(context, PREF);
    }

    static SharedPreferences preferences(Context context, String owner) {
        return userPreferences(context, PREF, owner);
    }

    public static String syncStatus(Context context) {
        return preferences(context).getString(SYNC_STATUS, CONNECTING);
    }

    public static boolean hasSnapshot(Context context) {
        return preferences(context).getBoolean("hasSnapshot", false);
    }

    public static void start(Context context) {
        if (!started) {
            app = context.getApplicationContext();
            started = true;
            FirebaseAuth.getInstance().addAuthStateListener(auth -> followAccount());
        }
        followAccount();
    }

    private static CollectionReference collection(String owner) {
        return FirebaseFirestore.getInstance().collection("users")
                .document(owner).collection("assignments");
    }

    private static void followAccount() {
        String owner = uid();
        if (!firstAccount && Objects.equals(activeUid, owner)
                && (owner == null || registration != null)) return;

        if (registration != null) {
            registration.remove();
            registration = null;
        }

        SharedPreferences state = app.getSharedPreferences("AssignmentSyncDeviceV2", Context.MODE_PRIVATE);
        String previous = state.getString("lastUid", null);
        if (previous != null && !previous.equals(owner)) {
            cancelUserAlarms(app, previous);
        }

        // Cancel old posted notifications when this update first runs or the account changes.
        if (!state.getBoolean("initialized", false) || !Objects.equals(previous, owner)) {
            NotificationManager nm = (NotificationManager) app.getSystemService(Context.NOTIFICATION_SERVICE);
            if (nm != null) nm.cancelAll();
        }

        SharedPreferences.Editor editor = state.edit().putBoolean("initialized", true);
        if (owner == null) editor.remove("lastUid"); else editor.putString("lastUid", owner);
        editor.apply();
        activeUid = owner;
        firstAccount = false;
        if (owner == null) return;

        SharedPreferences cache = preferences(app, owner);
        cache.edit().putString(SYNC_STATUS, CONNECTING).apply();

        registration = collection(owner).addSnapshotListener(MetadataChanges.INCLUDE,
                (snapshot, error) -> {
                    if (!Objects.equals(activeUid, owner) || !isCurrent(owner)) return;
                    if (error != null) {
                        Log.e("AssignmentStore", "Firestore listener failed", error);
                        cache.edit().putString(SYNC_STATUS, ERROR).apply();
                        if (registration != null) {
                            registration.remove();
                            registration = null;
                        }
                        return;
                    }

                    // Do not replace a confirmed mirror with incomplete cached query results.
                    if (snapshot == null || snapshot.getMetadata().isFromCache()
                            || snapshot.getMetadata().hasPendingWrites()) {
                        cache.edit().putString(SYNC_STATUS, CONNECTING).apply();
                        return;
                    }

                    try {
                        JSONArray list = new JSONArray();
                        Set<String> remaining = new HashSet<>();
                        for (DocumentSnapshot document : snapshot.getDocuments()) {
                            JSONObject item = new JSONObject();
                            item.put("id", document.getId());
                            for (String key : new String[]{"subject", "courseCode", "type", "title",
                                    "dueDate", "dueTime", "notes"}) {
                                Object value = document.get(key);
                                item.put(key, value instanceof String ? value : "");
                            }
                            Object due = document.get("deadlineMillis");
                            item.put("deadlineMillis", due instanceof Number ? ((Number) due).longValue() : 0L);
                            Object reminder = document.get("reminder");
                            item.put("reminder", !(reminder instanceof Boolean) || (Boolean) reminder);
                            item.put("status", "Completed".equals(document.get("status"))
                                    ? "Completed" : "In Progress");
                            list.put(item);
                            remaining.add(document.getId());
                        }

                        String old = cache.getString(KEY, "[]");
                        JSONArray previousList = new JSONArray(old);
                        for (int i = 0; i < previousList.length(); i++) {
                            JSONObject item = previousList.optJSONObject(i);
                            if (item == null) continue;
                            String id = item.optString("id");
                            if (!remaining.contains(id)) {
                                ReminderScheduler.cancelReminderForOwner(app, owner, id);
                                cancelPostedReminder(app, owner, id);
                            }
                        }

                        boolean changed = !old.equals(list.toString()) || !cache.getBoolean("hasSnapshot", false);
                        cache.edit().putString(KEY, list.toString())
                                .putString(SYNC_STATUS, SYNCED)
                                .putBoolean("hasSnapshot", true).apply();

                        if (changed) {
                            for (int i = 0; i < list.length(); i++) {
                                JSONObject item = list.getJSONObject(i);
                                ReminderScheduler.scheduleReminder(app, item);
                                if ("Completed".equals(item.optString("status"))
                                        || !item.optBoolean("reminder", true)) {
                                    cancelPostedReminder(app, owner, item.optString("id"));
                                }
                            }
                        }
                    } catch (JSONException | RuntimeException e) {
                        Log.e("AssignmentStore", "Unable to mirror assignments", e);
                        cache.edit().putString(SYNC_STATUS, ERROR).apply();
                    }
                });
    }

    public static int notificationId(String owner, String assignmentId) {
        return (owner + "/" + assignmentId).hashCode();
    }

    private static void cancelPostedReminder(Context context, String owner, String id) {
        NotificationManager nm = (NotificationManager) context.getSystemService(Context.NOTIFICATION_SERVICE);
        if (nm != null) nm.cancel(notificationId(owner, id));
    }

    private static void cancelUserAlarms(Context context, String owner) {
        try {
            JSONArray records = new JSONArray(preferences(context, owner).getString(KEY, "[]"));
            for (int i = 0; i < records.length(); i++) {
                JSONObject item = records.optJSONObject(i);
                if (item != null) ReminderScheduler.cancelReminderForOwner(context, owner, item.optString("id"));
            }
        } catch (JSONException e) {
            Log.e("AssignmentStore", "Unable to cancel account alarms", e);
        }
    }

    public static void beforeLogout(Context context) {
        String owner = uid();
        if (owner != null) cancelUserAlarms(context, owner);
        if (registration != null) {
            registration.remove();
            registration = null;
        }
        activeUid = null;
        NotificationManager nm = (NotificationManager) context.getSystemService(Context.NOTIFICATION_SERVICE);
        if (nm != null) nm.cancelAll();
    }

    public static Task<Void> save(String owner, JSONObject item, boolean editing) {
        if (!isCurrent(owner)) return Tasks.forException(new IllegalStateException("Please log in again."));
        String id = item.optString("id");
        if (id.isEmpty()) return Tasks.forException(new IllegalArgumentException("Assignment ID is missing."));
        DocumentReference ref = collection(owner).document(id);
        Map<String, Object> fields = new HashMap<>();
        fields.put("id", id);
        for (String key : new String[]{"subject", "courseCode", "type", "title", "dueDate", "dueTime", "notes"}) {
            fields.put(key, item.optString(key));
        }
        fields.put("deadlineMillis", item.optLong("deadlineMillis"));
        fields.put("reminder", item.optBoolean("reminder", true));
        fields.put("updatedAt", FieldValue.serverTimestamp());

        // A transaction prevents editing/deleting a task that no longer exists
        // and preserves a status changed on another device.
        return FirebaseFirestore.getInstance().runTransaction(transaction -> {
            DocumentSnapshot existing = transaction.get(ref);
            if (editing) {
                if (!existing.exists()) throw missing();
                transaction.update(ref, fields);
            } else {
                if (existing.exists()) throw new FirebaseFirestoreException("Assignment ID already exists",
                        FirebaseFirestoreException.Code.ALREADY_EXISTS);
                fields.put("status", "In Progress");
                fields.put("createdAt", FieldValue.serverTimestamp());
                transaction.set(ref, fields);
            }
            return null;
        });
    }

    public static Task<Void> updateStatus(String owner, String id, String status) {
        if (!isCurrent(owner)) return Tasks.forException(new IllegalStateException("Please log in again."));
        if (!"Completed".equals(status) && !"In Progress".equals(status)) {
            return Tasks.forException(new IllegalArgumentException("Invalid status."));
        }
        DocumentReference ref = collection(owner).document(id);
        return FirebaseFirestore.getInstance().runTransaction(transaction -> {
            if (!transaction.get(ref).exists()) throw missing();
            transaction.update(ref, "status", status, "updatedAt", FieldValue.serverTimestamp());
            return null;
        });
    }

    public static Task<Void> delete(String owner, String id) {
        if (!isCurrent(owner)) return Tasks.forException(new IllegalStateException("Please log in again."));
        DocumentReference ref = collection(owner).document(id);
        return FirebaseFirestore.getInstance().runTransaction(transaction -> {
            if (!transaction.get(ref).exists()) throw missing();
            transaction.delete(ref);
            return null;
        });
    }

    private static FirebaseFirestoreException missing() {
        return new FirebaseFirestoreException("Assignment no longer exists",
                FirebaseFirestoreException.Code.NOT_FOUND);
    }
}

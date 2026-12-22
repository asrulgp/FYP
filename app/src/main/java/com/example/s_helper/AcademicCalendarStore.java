package com.example.s_helper;

import android.content.Context;
import android.content.SharedPreferences;
import android.util.Log;

import com.google.android.gms.tasks.Task;
import com.google.android.gms.tasks.Tasks;
import com.google.firebase.auth.FirebaseAuth;
import com.google.firebase.firestore.DocumentReference;
import com.google.firebase.firestore.DocumentSnapshot;
import com.google.firebase.firestore.FieldValue;
import com.google.firebase.firestore.FirebaseFirestore;
import com.google.firebase.firestore.FirebaseFirestoreException;
import com.google.firebase.firestore.ListenerRegistration;
import com.google.firebase.firestore.MetadataChanges;

import org.json.JSONArray;
import org.json.JSONObject;
import org.json.JSONException;
import java.nio.charset.StandardCharsets;
import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.UUID;

/** One confirmed calendar per student. OCR drafts never enter the database. */
public final class AcademicCalendarStore {
    private static final String PREF = "AcademicCalendarDataV2";
    public static final String EVENTS_KEY = "confirmed_events";
    public static final String REVISION = "calendarRevision";
    public static final String SYNC_VERSION = "syncVersion";
    public static final String SYNC_STATUS = "syncStatus";
    public static final String CONNECTING = "connecting", SYNCED = "synced", ERROR = "error";
    private static Context app;
    private static boolean started, firstAccount = true;
    private static String activeUid;
    private static ListenerRegistration registration;

    private AcademicCalendarStore() {}

    public static SharedPreferences preferences(Context context) {
        return AssignmentStore.userPreferences(context, PREF);
    }

    private static SharedPreferences preferences(Context context, String uid) {
        return context.getSharedPreferences(PREF + "_uid_" + uid, Context.MODE_PRIVATE);
    }

    public static boolean hasSnapshot(Context context) {
        return preferences(context).getBoolean("hasSnapshot", false);
    }

    public static String syncStatus(Context context) {
        return preferences(context).getString(SYNC_STATUS, CONNECTING);
    }

    private static DocumentReference document(String uid) {
        return FirebaseFirestore.getInstance().collection("users").document(uid)
                .collection("academicCalendars").document("current");
    }

    public static void start(Context context) {
        if (!started) {
            app = context.getApplicationContext();
            started = true;
            FirebaseAuth.getInstance().addAuthStateListener(auth -> followAccount());
        }
        followAccount();
    }

    private static void followAccount() {
        String owner = AssignmentStore.uid();
        if (!firstAccount && Objects.equals(activeUid, owner)
                && (owner == null || registration != null)) return;
        if (registration != null) {
            registration.remove();
            registration = null;
        }
        activeUid = owner;
        firstAccount = false;
        // Cancel the old alarm and reschedule from the new account's confirmed cache.
        AcademicReminderReceiver.refresh(app);
        if (owner == null) return;
        SharedPreferences cache = preferences(app, owner);
        cache.edit().putString(SYNC_STATUS, CONNECTING).apply();
        registration = document(owner).addSnapshotListener(MetadataChanges.INCLUDE,
                (snapshot, error) -> {
                    if (!Objects.equals(activeUid, owner) || !AssignmentStore.isCurrent(owner)) return;
                    if (error != null) {
                        Log.e("AcademicCalendarStore", "Firestore listener failed", error);
                        cache.edit().putString(SYNC_STATUS, ERROR).apply();
                        if (registration != null) {
                            registration.remove();
                            registration = null;
                        }
                        return;
                    }
                    if (snapshot == null || snapshot.getMetadata().isFromCache()
                            || snapshot.getMetadata().hasPendingWrites()) {
                        cache.edit().putString(SYNC_STATUS, CONNECTING).apply();
                        return;
                    }
                    try {
                        String revision = null;
                        String json = "[]";
                        if (snapshot.exists()) {
                            Object v = snapshot.get("revision");
                            if (!(v instanceof String) || ((String) v).isEmpty())
                                throw new JSONException("Missing calendar revision");
                            revision = (String) v;
                            Object rows = snapshot.get("events");
                            if (!(rows instanceof List))
                                throw new JSONException("Missing calendar events");
                            JSONArray array = new JSONArray();
                            for (Object row : (List<?>) rows) {
                                if (!(row instanceof Map)) throw new JSONException("Invalid calendar event");
                                Map<?, ?> map = (Map<?, ?>) row;
                                JSONObject obj = new JSONObject();
                                for (String key : new String[]{"session","title","originalActivity","startDate","endDate"}) {
                                    Object field = map.get(key);
                                    if (!(field instanceof String)) throw new JSONException("Invalid event field: " + key);
                                    obj.put(key, field);
                                }
                                Object review = map.get("needsReview");
                                if (!(review instanceof Boolean) || (Boolean) review)
                                    throw new JSONException("Unconfirmed event");
                                obj.put("needsReview", false);
                                validate(obj);
                                array.put(obj);
                            }
                            json = array.toString();
                        }
                        boolean changed = !cache.getBoolean("hasSnapshot", false)
                                || !Objects.equals(cache.getString(REVISION, null), revision)
                                || !Objects.equals(cache.getString(EVENTS_KEY, "[]"), json);
                        SharedPreferences.Editor edit = cache.edit()
                                .putString(EVENTS_KEY, json).putBoolean("hasSnapshot", true)
                                .putString(SYNC_STATUS, SYNCED);
                        if (revision == null) edit.remove(REVISION);
                        else edit.putString(REVISION, revision);
                        if (changed) edit.putLong(SYNC_VERSION, cache.getLong(SYNC_VERSION, 0L) + 1L);
                        edit.apply();
                        if (changed) AcademicReminderReceiver.refresh(app);
                    } catch (JSONException | RuntimeException e) {
                        Log.e("AcademicCalendarStore", "Unable to cache confirmed calendar", e);
                        cache.edit().putString(SYNC_STATUS, ERROR).apply();
                    }
                });
    }

    private static boolean validDate(String date) {
        if (!date.matches("20[0-9]{2}-[0-9]{2}-[0-9]{2}")) return false;
        try {
            SimpleDateFormat format = new SimpleDateFormat("yyyy-MM-dd", Locale.ENGLISH);
            format.setLenient(false);
            return date.equals(format.format(format.parse(date)));
        } catch (Exception e) { return false; }
    }

    private static void validate(JSONObject item) throws JSONException {
        String start = item.getString("startDate"), end = item.getString("endDate");
        if (!validDate(start) || !validDate(end) || start.compareTo(end) > 0
                || item.getString("title").trim().isEmpty()
                || item.getString("session").trim().isEmpty() || item.getBoolean("needsReview"))
            throw new JSONException("Invalid or unconfirmed academic event");
    }

    public static Task<String> save(String owner, String json, String expectedRevision) {
        if (!AssignmentStore.isCurrent(owner))
            return Tasks.forException(new IllegalStateException("Please log in again."));
        if (json.getBytes(StandardCharsets.UTF_8).length > 200_000)
            return Tasks.forException(new IllegalArgumentException("Calendar is too large."));
        final ArrayList<Map<String, Object>> events = new ArrayList<>();
        try {
            JSONArray list = new JSONArray(json);
            if (list.length() == 0 || list.length() > 500)
                throw new JSONException("Calendar must contain 1–500 reviewed events");
            for (int i = 0; i < list.length(); i++) {
                JSONObject obj = list.getJSONObject(i);
                validate(obj);
                Map<String, Object> row = new HashMap<>();
                for (String key : new String[]{"session","title","originalActivity","startDate","endDate"})
                    row.put(key, obj.getString(key));
                row.put("needsReview", false);
                events.add(row);
            }
        } catch (JSONException e) {
            return Tasks.forException(e);
        }
        String revision = UUID.randomUUID().toString();
        Map<String, Object> fields = new HashMap<>();
        fields.put("events", events);
        fields.put("eventCount", events.size());
        fields.put("institution", "Institution B (Johor)");
        fields.put("revision", revision);
        fields.put("updatedAt", FieldValue.serverTimestamp());

        DocumentReference ref = document(owner);
        return FirebaseFirestore.getInstance().runTransaction(transaction -> {
            DocumentSnapshot old = transaction.get(ref);
            if (expectedRevision == null ? old.exists()
                    : (!old.exists() || !expectedRevision.equals(old.get("revision")))) {
                throw new FirebaseFirestoreException("Calendar changed on another device.",
                        FirebaseFirestoreException.Code.FAILED_PRECONDITION);
            }
            transaction.set(ref, fields);
            return revision;
        });
    }
}

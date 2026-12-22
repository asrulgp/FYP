package com.example.s_helper;

import android.content.Context;
import android.content.SharedPreferences;
import android.util.Log;

import com.google.android.gms.tasks.Task;
import com.google.android.gms.tasks.Tasks;
import com.google.firebase.Timestamp;
import com.google.firebase.auth.FirebaseAuth;
import com.google.firebase.firestore.CollectionReference;
import com.google.firebase.firestore.DocumentReference;
import com.google.firebase.firestore.DocumentSnapshot;
import com.google.firebase.firestore.FieldValue;
import com.google.firebase.firestore.FirebaseFirestore;
import com.google.firebase.firestore.FirebaseFirestoreException;
import com.google.firebase.firestore.ListenerRegistration;
import com.google.firebase.firestore.MetadataChanges;

import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.UUID;

/** Confirmed semester timetables from Firestore, with an account-scoped read cache. */
public final class TimetableStore {
    public static final String SYNC_STATUS = "syncStatus";
    public static final String SYNC_VERSION = "syncVersion";
    public static final String SYNCED = "synced";
    public static final String CONNECTING = "connecting";
    public static final String ERROR = "error";
    private static final String PREF = "TimetableDataV2";
    private static Context app;
    private static boolean started;
    private static boolean firstAccount = true;
    private static String activeUid;
    private static ListenerRegistration registration;

    private TimetableStore() {}

    public static SharedPreferences preferences(Context context) {
        return AssignmentStore.userPreferences(context, PREF);
    }

    private static SharedPreferences preferences(Context context, String uid) {
        return context.getSharedPreferences(PREF + "_uid_" + uid, Context.MODE_PRIVATE);
    }

    public static String syncStatus(Context context) {
        return preferences(context).getString(SYNC_STATUS, CONNECTING);
    }

    public static boolean hasSnapshot(Context context) {
        return preferences(context).getBoolean("hasSnapshot", false);
    }

    public static int semesterNumber(String semester) {
        if (semester == null || !semester.matches("Semester [1-9][0-9]*")) return -1;
        try { return Integer.parseInt(semester.substring(9)); }
        catch (NumberFormatException e) { return -1; }
    }

    public static String timetableKey(String semester) {
        return "timetable_semester_" + semesterNumber(semester);
    }

    public static String filenameKey(String semester) {
        return "filename_semester_" + semesterNumber(semester);
    }

    public static String revisionKey(String semester) {
        return "revision_semester_" + semesterNumber(semester);
    }

    public static String selectedText(Context context) {
        SharedPreferences prefs = preferences(context);
        String semester = prefs.getString("selectedSemester", "");
        return semesterNumber(semester) > 0 ? prefs.getString(timetableKey(semester), "") : "";
    }

    // Browsing a semester changes only the current device's selected semester.
    // The raw-text alias is maintained for the existing academic readers.
    public static void selectSemester(Context context, String semester) {
        if (AssignmentStore.uid() == null) return;
        SharedPreferences prefs = preferences(context);
        String selected = semesterNumber(semester) > 0 ? semester : "";
        SharedPreferences.Editor edit = prefs.edit().putString("selectedSemester", selected);
        if (selected.isEmpty()) edit.remove("timetable").remove("filename");
        else edit.putString("timetable", prefs.getString(timetableKey(selected), ""))
                .putString("filename", prefs.getString(filenameKey(selected), ""));
        edit.apply();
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
                .document(owner).collection("timetables");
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
        if (owner == null) return;
        SharedPreferences cache = preferences(app, owner);
        cache.edit().putString(SYNC_STATUS, CONNECTING).apply();

        registration = collection(owner).addSnapshotListener(MetadataChanges.INCLUDE,
                (snapshot, error) -> {
                    if (!Objects.equals(owner, activeUid) || !AssignmentStore.isCurrent(owner)) return;
                    if (error != null) {
                        Log.e("TimetableStore", "Firestore listener failed", error);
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
                        Map<String, String> records = new HashMap<>();
                        HashSet<String> extras = new HashSet<>(cache.getStringSet(
                                "extraSemesterNumbers", new HashSet<String>()));
                        long newest = Long.MIN_VALUE;
                        int newestNumber = -1;
                        for (DocumentSnapshot doc : snapshot.getDocuments()) {
                            String id = doc.getId();
                            if (!id.matches("semester_[1-9][0-9]*")) continue;
                            int n;
                            try { n = Integer.parseInt(id.substring(9)); }
                            catch (NumberFormatException e) { continue; }
                            Object rawValue = doc.get("timetableText");
                            if (!(rawValue instanceof String) || ((String) rawValue).trim().isEmpty()) continue;
                            Object filename = doc.get("filename");
                            Object version = doc.get("revision");
                            records.put("timetable_" + id, (String) rawValue);
                            records.put("filename_" + id, filename instanceof String ? (String) filename : "");
                            records.put("revision_" + id, version instanceof String ? (String) version : "");
                            if (n > 5) extras.add(String.valueOf(n));
                            Object updated = doc.get("updatedAt");
                            long time = updated instanceof Timestamp ? ((Timestamp) updated).toDate().getTime() : 0L;
                            if (time > newest || (time == newest && n > newestNumber)) {
                                newest = time;
                                newestNumber = n;
                            }
                        }

                        SharedPreferences.Editor edit = cache.edit();
                        boolean changed = !cache.getBoolean("hasSnapshot", false);
                        for (String key : cache.getAll().keySet()) {
                            if ((key.startsWith("timetable_semester_") || key.startsWith("filename_semester_")
                                    || key.startsWith("revision_semester_")) && !records.containsKey(key)) {
                                edit.remove(key);
                                changed = true;
                            }
                        }
                        for (Map.Entry<String, String> item : records.entrySet()) {
                            if (!Objects.equals(cache.getString(item.getKey(), null), item.getValue())) {
                                edit.putString(item.getKey(), item.getValue());
                                changed = true;
                            }
                        }
                        if (!extras.equals(cache.getStringSet("extraSemesterNumbers", new HashSet<String>()))) {
                            changed = true;
                            edit.putStringSet("extraSemesterNumbers", extras);
                        }
                        String selected = cache.getString("selectedSemester", "");
                        // Fresh device: show the latest confirmed semester automatically.
                        // An explicit selection (including "Select Semester") stays local.
                        if (!cache.contains("selectedSemester") && newestNumber > 0) {
                            selected = "Semester " + newestNumber;
                            edit.putString("selectedSemester", selected);
                            changed = true;
                        }
                        String raw = records.getOrDefault(timetableKey(selected), "");
                        String name = records.getOrDefault(filenameKey(selected), "");
                        edit.putString("timetable", raw).putString("filename", name);
                        edit.putBoolean("hasSnapshot", true).putString(SYNC_STATUS, SYNCED);
                        if (changed) edit.putLong(SYNC_VERSION, cache.getLong(SYNC_VERSION, 0) + 1L);
                        edit.apply();
                    } catch (RuntimeException e) {
                        Log.e("TimetableStore", "Unable to cache confirmed timetables", e);
                        cache.edit().putString(SYNC_STATUS, ERROR).apply();
                    }
                });
    }

    // One document per confirmed semester, with a revision to catch cross-device conflicts.
    // No file bytes or unconfirmed OCR drafts are sent to Firebase.
    public static Task<String> save(String owner, String semester, String filename, String text,
                                    List<TimetableClass> classes, String expectedRevision) {
        if (!AssignmentStore.isCurrent(owner)) {
            return Tasks.forException(new IllegalStateException("Please log in again."));
        }
        int n = semesterNumber(semester);
        if (n < 1 || text.trim().isEmpty() || classes.isEmpty()) {
            return Tasks.forException(new IllegalArgumentException("Select a semester with valid classes."));
        }
        // A Firestore document has a finite size. Keep a conservative limit
        // for the duplicated normalized text + session fields.
        if (text.getBytes(StandardCharsets.UTF_8).length > 200_000 || classes.size() > 500) {
            return Tasks.forException(new IllegalArgumentException("Timetable is too large."));
        }

        DocumentReference ref = collection(owner).document("semester_" + n);
        String revision = UUID.randomUUID().toString();
        ArrayList<Map<String, Object>> sessions = new ArrayList<>();
        for (TimetableClass c : classes) {
            Map<String, Object> row = new HashMap<>();
            row.put("subject", c.subject);
            row.put("courseCode", c.courseCode);
            row.put("day", c.day);
            row.put("startTime", c.startTime);
            row.put("endTime", c.endTime);
            row.put("room", c.room);
            row.put("componentInfo", c.componentInfo);
            sessions.add(row);
        }
        Map<String, Object> fields = new HashMap<>();
        fields.put("semester", semester);
        fields.put("semesterNumber", n);
        fields.put("filename", filename);
        fields.put("timetableText", text);
        fields.put("classes", sessions);
        fields.put("totalSessions", sessions.size());
        fields.put("revision", revision);
        fields.put("updatedAt", FieldValue.serverTimestamp());

        return FirebaseFirestore.getInstance().runTransaction(transaction -> {
            DocumentSnapshot existing = transaction.get(ref);
            if (expectedRevision == null ? existing.exists()
                    : (!existing.exists() || !expectedRevision.equals(existing.get("revision")))) {
                throw new FirebaseFirestoreException("Timetable changed on another device.",
                        FirebaseFirestoreException.Code.FAILED_PRECONDITION);
            }
            transaction.set(ref, fields);
            return revision;
        });
    }
}

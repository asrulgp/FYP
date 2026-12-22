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
import org.json.JSONException;
import org.json.JSONObject;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.EnumMap;
import java.util.EnumSet;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Iterator;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.UUID;

/** Confirmed records only, isolated by Firebase UID and semester. */
public final class AcademicDataStore {
    public enum Kind {
        FINAL("finalResults", "FinalResultDataV2"),
        ESTIMATE("cgpaEstimates", "CGPADataV2"),
        COURSEWORK("coursework", "SHelperAcademicV2"),
        TARGET("academicTargets", "AcademicTargetsCloudV1");
        final String collection, pref;
        Kind(String collection, String pref) { this.collection = collection; this.pref = pref; }
    }

    public static final String SYNC_VERSION = "academicSyncVersion";
    public static final String SYNC_STATUS = "academicSyncStatus";
    public static final String SYNCED = "synced", CONNECTING = "connecting", ERROR = "error";
    private static final String RECORD = "record_semester_", REVISION = "revision_semester_";
    private static final EnumSet<Kind> requested = EnumSet.noneOf(Kind.class);
    private static final EnumMap<Kind, ListenerRegistration> listeners = new EnumMap<>(Kind.class);
    private static Context app;
    private static String activeUid;
    private static boolean started;

    private AcademicDataStore() {}

    public static SharedPreferences preferences(Context context, Kind kind) {
        return AssignmentStore.userPreferences(context, kind.pref);
    }

    private static SharedPreferences preferences(Context context, Kind kind, String uid) {
        return context.getSharedPreferences(kind.pref + "_uid_" + uid, Context.MODE_PRIVATE);
    }

    public static String syncStatus(Context context, Kind kind) {
        return preferences(context, kind).getString(SYNC_STATUS, CONNECTING);
    }

    public static boolean hasSnapshot(Context context, Kind kind) {
        return preferences(context, kind).getBoolean("hasSnapshot", false);
    }

    public static String revision(Context context, Kind kind, int semester) {
        return preferences(context, kind).getString(REVISION + semester, null);
    }

    public static JSONObject record(Context context, Kind kind, int semester) throws JSONException {
        String raw = preferences(context, kind).getString(RECORD + semester, null);
        return raw == null ? null : new JSONObject(raw);
    }

    public static JSONObject records(Context context, Kind kind) throws JSONException {
        JSONObject result = new JSONObject();
        SharedPreferences prefs = preferences(context, kind);
        for (String key : prefs.getAll().keySet()) {
            if (!key.startsWith(RECORD)) continue;
            String raw = prefs.getString(key, null);
            if (raw != null) result.put(key.substring(RECORD.length()), new JSONObject(raw));
        }
        return result;
    }

    public static JSONArray subjects(Context context, Kind kind, int semester) throws JSONException {
        JSONObject record = record(context, kind, semester);
        return record == null ? new JSONArray() : record.getJSONArray("subjects");
    }

    public static JSONArray allSubjects(Context context, Kind kind) throws JSONException {
        JSONArray result = new JSONArray();
        JSONObject records = records(context, kind);
        Iterator<String> keys = records.keys();
        while (keys.hasNext()) {
            JSONArray subjects = records.getJSONObject(keys.next()).getJSONArray("subjects");
            for (int i = 0; i < subjects.length(); i++) result.put(subjects.getJSONObject(i));
        }
        return result;
    }

    public static void start(Context context, Kind kind) {
        requested.add(kind);
        if (!started) {
            app = context.getApplicationContext();
            started = true;
            FirebaseAuth.getInstance().addAuthStateListener(auth -> followAccount());
        }
        followAccount();
    }

    private static void followAccount() {
        String owner = AssignmentStore.uid();
        if (!Objects.equals(activeUid, owner)) {
            for (ListenerRegistration listener : listeners.values()) listener.remove();
            listeners.clear();
            activeUid = owner;
        }
        if (owner == null) return;
        for (Kind kind : requested) {
            if (!listeners.containsKey(kind)) listen(owner, kind);
        }
    }

    private static DocumentReference document(Kind kind, String owner, int semester) {
        return FirebaseFirestore.getInstance().collection("users").document(owner)
                .collection(kind.collection).document("semester_" + semester);
    }

    private static void listen(String owner, Kind kind) {
        SharedPreferences cache = preferences(app, kind, owner);
        cache.edit().putString(SYNC_STATUS, CONNECTING).apply();
        ListenerRegistration registration = FirebaseFirestore.getInstance().collection("users")
                .document(owner).collection(kind.collection)
                .addSnapshotListener(MetadataChanges.INCLUDE, (snapshot, error) -> {
                    if (!Objects.equals(activeUid, owner) || !AssignmentStore.isCurrent(owner)) return;
                    if (error != null) {
                        Log.e("AcademicDataStore", kind.collection + " listener failed", error);
                        cache.edit().putString(SYNC_STATUS, ERROR).apply();
                        ListenerRegistration old = listeners.remove(kind);
                        if (old != null) old.remove();
                        return;
                    }
                    if (snapshot == null || snapshot.getMetadata().isFromCache()
                            || snapshot.getMetadata().hasPendingWrites()) {
                        cache.edit().putString(SYNC_STATUS, CONNECTING).apply();
                        return;
                    }
                    try {
                        Map<Integer, JSONObject> records = new HashMap<>();
                        Map<Integer, String> revisions = new HashMap<>();
                        for (DocumentSnapshot doc : snapshot.getDocuments()) {
                            if (!doc.getId().matches("semester_[1-9][0-9]*")) continue;
                            int n;
                            try { n = Integer.parseInt(doc.getId().substring(9)); }
                            catch (NumberFormatException e) { continue; }
                            Object v = doc.get("revision");
                            if (!(v instanceof String) || ((String) v).isEmpty())
                                throw new JSONException("Missing revision in " + doc.getId());
                            Map<String, Object> fields = new HashMap<>(doc.getData());
                            fields.remove("revision");
                            fields.remove("updatedAt");
                            JSONObject data = fromMap(fields);
                            validate(kind, n, data);
                            records.put(n, data);
                            revisions.put(n, (String) v);
                        }
                        boolean changed = !cache.getBoolean("hasSnapshot", false);
                        SharedPreferences.Editor edit = cache.edit();
                        for (String key : cache.getAll().keySet()) {
                            if (!key.startsWith(RECORD)) continue;
                            int n;
                            try { n = Integer.parseInt(key.substring(RECORD.length())); }
                            catch (NumberFormatException e) { continue; }
                            if (!records.containsKey(n)) {
                                edit.remove(key).remove(REVISION + n);
                                changed = true;
                            }
                        }
                        for (Map.Entry<Integer, JSONObject> entry : records.entrySet()) {
                            int n = entry.getKey();
                            String revision = revisions.get(n);
                            if (!Objects.equals(cache.getString(REVISION + n, null), revision)
                                    || !cache.contains(RECORD + n)) {
                                edit.putString(RECORD + n, entry.getValue().toString())
                                        .putString(REVISION + n, revision);
                                changed = true;
                            }
                        }
                        edit.putBoolean("hasSnapshot", true).putString(SYNC_STATUS, SYNCED);
                        if (changed) edit.putLong(SYNC_VERSION, cache.getLong(SYNC_VERSION, 0L) + 1L);
                        edit.apply();
                    } catch (JSONException | RuntimeException e) {
                        Log.e("AcademicDataStore", "Unable to cache " + kind.collection, e);
                        cache.edit().putString(SYNC_STATUS, ERROR).apply();
                    }
                });
        listeners.put(kind, registration);
    }

    // Convert nested assessment/subject maps without uploading a PDF or image.
    private static JSONObject fromMap(Map<?, ?> map) throws JSONException {
        JSONObject result = new JSONObject();
        for (Map.Entry<?, ?> item : map.entrySet())
            result.put(String.valueOf(item.getKey()), fromValue(item.getValue()));
        return result;
    }

    private static Object fromValue(Object value) throws JSONException {
        if (value == null) return JSONObject.NULL;
        if (value instanceof Map) return fromMap((Map<?, ?>) value);
        if (value instanceof List) {
            JSONArray result = new JSONArray();
            for (Object item : (List<?>) value) result.put(fromValue(item));
            return result;
        }
        if (value instanceof String || value instanceof Boolean || value instanceof Number) return value;
        throw new JSONException("Unsupported Firestore value");
    }

    private static Map<String, Object> toMap(JSONObject data) throws JSONException {
        Map<String, Object> result = new HashMap<>();
        Iterator<String> keys = data.keys();
        while (keys.hasNext()) {
            String key = keys.next();
            result.put(key, toValue(data.get(key)));
        }
        return result;
    }

    private static Object toValue(Object value) throws JSONException {
        if (value == JSONObject.NULL) return null;
        if (value instanceof JSONObject) return toMap((JSONObject) value);
        if (value instanceof JSONArray) {
            ArrayList<Object> result = new ArrayList<>();
            JSONArray array = (JSONArray) value;
            for (int i = 0; i < array.length(); i++) result.add(toValue(array.get(i)));
            return result;
        }
        if (value instanceof String || value instanceof Boolean || value instanceof Number) return value;
        throw new JSONException("Unsupported JSON value");
    }

    private static void validate(Kind kind, int semester, JSONObject data) throws JSONException {
        if (semester <= 0 || data.getInt("semester") != semester)
            throw new JSONException("Invalid semester");
        JSONArray list = data.getJSONArray("subjects");
        if (list.length() > 300 || (kind != Kind.ESTIMATE && kind != Kind.TARGET && list.length() == 0))
            throw new JSONException("Invalid subject count");
        if (kind == Kind.TARGET) {
            validateTargets(semester, data, list);
            return;
        }
        if (kind == Kind.FINAL) {
            double gpa = data.getDouble("gpa"), cgpa = data.getDouble("cgpa");
            if (!Double.isFinite(gpa) || !Double.isFinite(cgpa) || gpa < 0 || gpa > 4 || cgpa < 0 || cgpa > 4)
                throw new JSONException("Invalid official grades");
        }
        HashSet<String> ids = new HashSet<>();
        for (int i = 0; i < list.length(); i++) {
            JSONObject subject = list.getJSONObject(i);
            if (subject.getString("courseCode").trim().isEmpty() || subject.getString("subjectName").trim().isEmpty())
                throw new JSONException("Invalid subject");
            if (kind == Kind.ESTIMATE) {
                String id = subject.getString("id");
                double gp = subject.getDouble("gradePoint");
                if (id.isEmpty() || !ids.add(id) || subject.getInt("semester") != semester
                        || subject.getInt("creditHours") <= 0 || !Double.isFinite(gp) || gp < 0 || gp > 4)
                    throw new JSONException("Invalid calculated subject");
            }
        }
    }

    private static void validateTargets(int semester, JSONObject record, JSONArray targets) throws JSONException {
        if (semester < 1 || semester > 6 || record.getInt("subjectCount") != targets.length())
            throw new JSONException("Invalid target semester.");
        for (String key : new String[]{"gpaGoalHundredths", "cgpaGoalHundredths"}) {
            if (!record.has(key)) continue;
            double goal = record.getDouble(key);
            if (!Double.isFinite(goal) || goal < 0 || goal > 400 || goal != Math.floor(goal))
                throw new JSONException("Invalid GPA/CGPA goal.");
        }
        HashSet<String> names = new HashSet<>();
        for (int i = 0; i < targets.length(); i++) {
            JSONObject target = targets.getJSONObject(i);
            String name = TargetStore.normalizeName(target.getString("subjectName"));
            double credit = target.getDouble("creditHours");
            double gp = target.getDouble("gradePoint");
            if (name.isEmpty() || !names.add(name) || target.getInt("semester") != semester
                    || credit < 1 || credit > 99 || credit != Math.floor(credit)
                    || !Double.isFinite(gp) || gp < 0 || gp > 4
                    || target.getString("targetGrade").trim().isEmpty())
                throw new JSONException("Invalid subject target.");
            for (String key : new String[]{"pbMarks", "pbWeight", "finalWeight", "requiredExamMarks"}) {
                double value = target.getDouble(key);
                if (!Double.isFinite(value) || value < 0 || value > 100)
                    throw new JSONException("Invalid target marks or weighting.");
            }
            double pbWeight = target.getDouble("pbWeight");
            if (pbWeight <= 0 || Math.abs(pbWeight + target.getDouble("finalWeight") - 100) > 0.001)
                throw new JSONException("Invalid target weighting.");
        }
    }

    public static Task<String> save(Context context, Kind kind, String owner, int semester,
                                    JSONObject data, String expectedRevision) {
        if (!AssignmentStore.isCurrent(owner))
            return Tasks.forException(new IllegalStateException("Please log in again."));
        final Map<String, Object> fields;
        final String json = data.toString();
        try {
            validate(kind, semester, data);
            if (json.getBytes(StandardCharsets.UTF_8).length > 180_000)
                throw new JSONException("This semester record is too large.");
            fields = toMap(data);
        } catch (JSONException e) {
            return Tasks.forException(e);
        }
        String revision = UUID.randomUUID().toString();
        fields.put("revision", revision);
        fields.put("updatedAt", FieldValue.serverTimestamp());
        DocumentReference ref = document(kind, owner, semester);
        Context application = context.getApplicationContext();

        return FirebaseFirestore.getInstance().<String>runTransaction(transaction -> {
            if (!AssignmentStore.isCurrent(owner))
                throw new FirebaseFirestoreException("Account changed.", FirebaseFirestoreException.Code.UNAUTHENTICATED);
            DocumentSnapshot old = transaction.get(ref);
            if (expectedRevision == null ? old.exists()
                    : (!old.exists() || !expectedRevision.equals(old.get("revision")))) {
                throw new FirebaseFirestoreException("Semester changed on another device.",
                        FirebaseFirestoreException.Code.FAILED_PRECONDITION);
            }
            transaction.set(ref, fields);
            return revision;
        }).onSuccessTask(savedRevision -> {
            // This is an acknowledged server write, NOT an optimistic offline edit.
            // If a newer snapshot is already in the cache, do not replace it.
            if (AssignmentStore.isCurrent(owner)) {
                SharedPreferences cache = preferences(application, kind, owner);
                if (Objects.equals(cache.getString(REVISION + semester, null), expectedRevision)) {
                    cache.edit().putString(RECORD + semester, json)
                            .putString(REVISION + semester, savedRevision)
                            .putLong(SYNC_VERSION, cache.getLong(SYNC_VERSION, 0L) + 1L).apply();
                }
            }
            return Tasks.forResult(savedRevision);
        });
    }

    public static boolean isConflict(Exception error) {
        return error instanceof FirebaseFirestoreException
                && ((FirebaseFirestoreException) error).getCode()
                == FirebaseFirestoreException.Code.FAILED_PRECONDITION;
    }
}

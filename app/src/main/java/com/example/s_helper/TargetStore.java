package com.example.s_helper;

import android.content.Context;
import android.content.SharedPreferences;
import android.util.Log;

import com.google.android.gms.tasks.Task;
import com.google.android.gms.tasks.Tasks;

import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.Locale;
import java.util.Objects;

/**
 * Confirmed planner data only. One independent, revision-protected cloud
 * document per semester. Never reads, imports or deletes old TargetData,
 * GPAGoalData or CGPATargetData preferences.
 */
public final class TargetStore {
    private static final AcademicDataStore.Kind KIND = AcademicDataStore.Kind.TARGET;
    private static final String GPA = "gpaGoalHundredths", CGPA = "cgpaGoalHundredths";
    private TargetStore() {}

    public static void start(Context context) {
        AcademicDataStore.start(context, KIND);
    }
    public static SharedPreferences preferences(Context context) {
        return AcademicDataStore.preferences(context, KIND);
    }
    public static boolean hasSnapshot(Context context) {
        return AssignmentStore.uid() != null && AcademicDataStore.hasSnapshot(context, KIND);
    }
    public static String syncStatus(Context context) {
        return AcademicDataStore.syncStatus(context, KIND);
    }
    public static boolean ready(Context context) {
        return hasSnapshot(context) && AcademicDataStore.SYNCED.equals(syncStatus(context));
    }
    public static String revision(Context context, int semester) {
        return AcademicDataStore.revision(context, KIND, semester);
    }

    static String normalizeName(String name) {
        return name.trim().replaceAll("\\s+", " ").toLowerCase(Locale.ROOT);
    }
    private static boolean matchesTarget(JSONObject target, String name, int semester) {
        return target != null && target.optInt("semester") == semester
                && normalizeName(target.optString("subjectName")).equals(normalizeName(name));
    }

    public static JSONArray getTargets(Context context) {
        JSONArray results = new JSONArray();
        if (AssignmentStore.uid() == null) return results;
        try {
            for (int semester = 1; semester <= 6; semester++) {
                JSONArray subjects = AcademicDataStore.subjects(context, KIND, semester);
                for (int i = 0; i < subjects.length(); i++) results.put(subjects.getJSONObject(i));
            }
        } catch (JSONException ex) {
            Log.e("TargetStore", "Unable to load cloud targets", ex);
            return new JSONArray();
        }
        return results;
    }

    public static JSONObject findTarget(Context context, String subjectName, int semester) {
        if (AssignmentStore.uid() == null || subjectName == null) return null;
        try {
            JSONArray subjects = AcademicDataStore.subjects(context, KIND, semester);
            for (int i = 0; i < subjects.length(); i++) {
                JSONObject target = subjects.optJSONObject(i);
                if (matchesTarget(target, subjectName, semester)) return target;
            }
        } catch (JSONException ex) { Log.e("TargetStore", "Unable to find target", ex); }
        return null;
    }

    private static int getGoal(Context context, int semester, String field, int fallback) {
        if (AssignmentStore.uid() == null) return fallback;
        try {
            JSONObject record = AcademicDataStore.record(context, KIND, semester);
            int n = record == null ? fallback : record.optInt(field, fallback);
            return n >= 0 && n <= 400 ? n : fallback;
        } catch (JSONException ex) { return fallback; }
    }
    public static int gpaGoal(Context context, int semester, int fallback) {
        return getGoal(context, semester, GPA, fallback);
    }
    public static int cgpaGoal(Context context, int semester, int fallback) {
        return getGoal(context, semester, CGPA, fallback);
    }

    // Check revision before constructing a replacement; the server transaction
    // also compares this revision in case another device writes in the meantime.
    private static JSONObject editable(Context context, String owner, int semester,
                                       String expectedRevision) throws JSONException {
        if (!AssignmentStore.isCurrent(owner)) throw new JSONException("Please log in again.");
        if (semester < 1 || semester > 6) throw new JSONException("Invalid semester.");
        if (!ready(context)) throw new JSONException("Wait for Firebase to sync and try again.");
        if (!Objects.equals(revision(context, semester), expectedRevision))
            throw new JSONException("This semester changed. Reopen the editor and try again.");
        JSONObject record = AcademicDataStore.record(context, KIND, semester);
        if (record == null) {
            if (expectedRevision != null) throw new JSONException("Semester data changed.");
            record = new JSONObject();
            record.put("semester", semester);
            record.put("subjects", new JSONArray());
        }
        return record;
    }
    private static Task<String> save(Context context, String owner, int semester,
                                     JSONObject data, String revision) throws JSONException {
        data.put("subjectCount", data.getJSONArray("subjects").length());
        return AcademicDataStore.save(context, KIND, owner, semester, data, revision);
    }

    public static Task<String> saveTarget(Context context, String owner, JSONObject target,
                                          String expectedRevision, String originalName) {
        int semester = target.optInt("semester");
        try {
            JSONObject data = editable(context, owner, semester, expectedRevision);
            JSONArray subjects = data.getJSONArray("subjects");
            String name = target.getString("subjectName");
            String original = originalName == null ? name : originalName;
            int match = -1;
            for (int i = 0; i < subjects.length(); i++) {
                JSONObject current = subjects.getJSONObject(i);
                if (matchesTarget(current, original, semester)) match = i;
                else if (matchesTarget(current, name, semester))
                    throw new JSONException("A target with that subject name already exists.");
            }
            if (originalName != null && match < 0)
                throw new JSONException("This target no longer exists. Reopen the planner.");
            JSONObject copy = new JSONObject(target.toString());
            if (match >= 0) subjects.put(match, copy);
            else subjects.put(copy);
            return save(context, owner, semester, data, expectedRevision);
        } catch (JSONException e) {
            return Tasks.forException(e);
        }
    }

    public static Task<String> deleteTarget(Context context, String owner, String subjectName,
                                            int semester, String expectedRevision) {
        try {
            JSONObject data = editable(context, owner, semester, expectedRevision);
            JSONArray subjects = data.getJSONArray("subjects"), remaining = new JSONArray();
            boolean deleted = false;
            for (int i = 0; i < subjects.length(); i++) {
                JSONObject target = subjects.getJSONObject(i);
                if (matchesTarget(target, subjectName, semester)) deleted = true;
                else remaining.put(target);
            }
            if (!deleted) throw new JSONException("Target no longer exists.");
            data.put("subjects", remaining);
            return save(context, owner, semester, data, expectedRevision);
        } catch (JSONException e) { return Tasks.forException(e); }
    }

    // The recommendation dialog operates on one semester. All recommended
    // changes commit together, or none are saved if its source data changed.
    public static Task<String> updateRecommendedTargets(Context context, String owner,
            ArrayList<JSONObject> updatedTargets, String expectedRevision) {
        try {
            if (updatedTargets == null || updatedTargets.isEmpty())
                throw new JSONException("No recommended targets.");
            int semester = updatedTargets.get(0).getInt("semester");
            JSONObject data = editable(context, owner, semester, expectedRevision);
            JSONArray subjects = data.getJSONArray("subjects");
            HashSet<String> changed = new HashSet<>();
            for (JSONObject target : updatedTargets) {
                if (target.getInt("semester") != semester
                        || !changed.add(normalizeName(target.getString("subjectName"))))
                    throw new JSONException("Invalid recommendation list.");
                boolean found = false;
                for (int i = 0; i < subjects.length(); i++) {
                    if (matchesTarget(subjects.getJSONObject(i), target.getString("subjectName"), semester)) {
                        subjects.put(i, new JSONObject(target.toString()));
                        found = true;
                        break;
                    }
                }
                if (!found) throw new JSONException("A target changed. Reopen recommendations.");
            }
            return save(context, owner, semester, data, expectedRevision);
        } catch (JSONException e) { return Tasks.forException(e); }
    }

    public static Task<String> saveGpaGoal(Context context, String owner, int semester,
                                           int hundredths, String expectedRevision) {
        return saveGoal(context, owner, semester, GPA, hundredths, expectedRevision);
    }
    public static Task<String> saveCgpaGoal(Context context, String owner, int semester,
                                            int hundredths, String expectedRevision) {
        return saveGoal(context, owner, semester, CGPA, hundredths, expectedRevision);
    }
    private static Task<String> saveGoal(Context context, String owner, int semester,
                                         String key, int hundredths, String expectedRevision) {
        try {
            if (hundredths < 0 || hundredths > 400) throw new JSONException("Invalid goal.");
            JSONObject data = editable(context, owner, semester, expectedRevision);
            data.put(key, hundredths);
            return save(context, owner, semester, data, expectedRevision);
        } catch (JSONException e) { return Tasks.forException(e); }
    }

    public static String errorMessage(Exception error) {
        if (AcademicDataStore.isConflict(error))
            return "This semester changed on another device. Reopen and try again.";
        if (error instanceof JSONException && error.getMessage() != null)
            return error.getMessage();
        return "Unable to sync target. Check your Internet connection and try again.";
    }
}

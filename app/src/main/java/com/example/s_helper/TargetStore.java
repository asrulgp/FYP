package com.example.s_helper;

import android.content.Context;
import android.content.SharedPreferences;
import android.util.Log;

import org.json.JSONArray;
import org.json.JSONObject;
import org.json.JSONException;
import java.util.ArrayList;
public class TargetStore {

    private static final String PREF_NAME = "TargetData";

    private static final String KEY = "targets";

    // Retrieve all saved targets

    public static JSONArray getTargets(Context context) {

        SharedPreferences preferences =
                context.getSharedPreferences(
                        PREF_NAME,
                        Context.MODE_PRIVATE);

        try {

            return new JSONArray(
                    preferences.getString(KEY, "[]"));

        } catch (JSONException e) {

            Log.e("TargetStore",
                    "Unable to load targets", e);

            return new JSONArray();
        }
    }

    // Check whether two targets belong to the same subject

    private static boolean matchesTarget(
            JSONObject target,
            String subjectName,
            int semester) {

        return target.optInt("semester") == semester
                && target.optString("subjectName")
                .equalsIgnoreCase(subjectName);
    }

    // Find an individual saved target

    public static JSONObject findTarget(
            Context context,
            String subjectName,
            int semester) {

        JSONArray targets = getTargets(context);

        for (int i = 0; i < targets.length(); i++) {

            JSONObject target =
                    targets.optJSONObject(i);

            if (target != null
                    && matchesTarget(
                    target,
                    subjectName,
                    semester)) {

                return target;
            }
        }

        return null;
    }

    // Save or update target

    public static synchronized boolean saveTarget(
            Context context,
            JSONObject target) {

        JSONArray targets = getTargets(context);

        try {

            boolean updated = false;

            String subjectName =
                    target.optString("subjectName");

            int semester =
                    target.optInt("semester");

            for (int i = 0; i < targets.length(); i++) {

                JSONObject existing =
                        targets.optJSONObject(i);

                if (existing != null
                        && matchesTarget(
                        existing,
                        subjectName,
                        semester)) {

                    targets.put(i, target);

                    updated = true;

                    break;
                }
            }

            if (!updated) {

                targets.put(target);
            }

            return saveAllTargets(context, targets);

        } catch (JSONException e) {

            Log.e("TargetStore",
                    "Unable to save target", e);

            return false;
        }
    }

    // Delete individual target

    public static synchronized boolean deleteTarget(
            Context context,
            String subjectName,
            int semester) {

        JSONArray targets = getTargets(context);

        JSONArray updatedTargets = new JSONArray();

        boolean deleted = false;

        for (int i = 0; i < targets.length(); i++) {

            JSONObject target =
                    targets.optJSONObject(i);

            if (target == null) {

                continue;
            }

            if (matchesTarget(
                    target,
                    subjectName,
                    semester)) {

                deleted = true;

            } else {

                updatedTargets.put(target);
            }
        }

        if (!deleted) {

            return false;
        }

        return saveAllTargets(context, updatedTargets);
    }

    // Save updated JSON array

    private static boolean saveAllTargets(
            Context context,
            JSONArray targets) {

        SharedPreferences preferences =
                context.getSharedPreferences(
                        PREF_NAME,
                        Context.MODE_PRIVATE);

        return preferences.edit()
                .putString(KEY, targets.toString())
                .commit();
    }
    // Update recommended subject targets together

    public static synchronized boolean updateRecommendedTargets(
            Context context,
            ArrayList<JSONObject> updatedTargets) {

        JSONArray targets =
                getTargets(context);

        try {

            for (JSONObject updatedTarget : updatedTargets) {

                String subjectName =
                        updatedTarget.optString("subjectName");

                int semester =
                        updatedTarget.optInt("semester");

                boolean found = false;

                for (int i = 0; i < targets.length(); i++) {

                    JSONObject existing =
                            targets.optJSONObject(i);

                    if (existing != null
                            && matchesTarget(
                            existing,
                            subjectName,
                            semester)) {

                        targets.put(i, updatedTarget);

                        found = true;

                        break;
                    }
                }

                if (!found) {

                    return false;
                }
            }

            return saveAllTargets(
                    context,
                    targets);

        } catch (JSONException e) {

            Log.e(
                    "TargetStore",
                    "Unable to apply recommendations",
                    e);

            return false;
        }
    }
}
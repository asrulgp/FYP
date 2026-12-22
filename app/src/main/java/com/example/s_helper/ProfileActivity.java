package com.example.s_helper;

import android.content.Intent;
import android.os.Bundle;
import android.util.Log;
import android.view.View;
import android.widget.Button;
import android.widget.TextView;
import android.widget.Toast;

import androidx.appcompat.app.AlertDialog;
import androidx.appcompat.app.AppCompatActivity;
import androidx.core.graphics.Insets;
import androidx.core.view.ViewCompat;
import androidx.core.view.WindowCompat;
import androidx.core.view.WindowInsetsCompat;

import com.google.firebase.auth.FirebaseAuth;
import com.google.firebase.auth.FirebaseUser;
import com.google.firebase.firestore.FirebaseFirestore;

public class ProfileActivity extends AppCompatActivity {

    private TextView tvProfileName, tvProfileMatric, tvProfileEmail;
    private TextView tvProfileProgramme, tvProfileStatus;
    private Button btnRetryProfile;

    private FirebaseAuth mAuth;
    private FirebaseFirestore db;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        WindowCompat.setDecorFitsSystemWindows(getWindow(), false);
        setContentView(R.layout.activity_profile);

        ViewCompat.setOnApplyWindowInsetsListener(
                findViewById(R.id.profileRoot), (v, insets) -> {
                    Insets systemBars = insets.getInsets(
                            WindowInsetsCompat.Type.systemBars());
                    v.setPadding(systemBars.left, systemBars.top,
                            systemBars.right, systemBars.bottom);
                    return insets;
                });

        mAuth = FirebaseAuth.getInstance();
        db = FirebaseFirestore.getInstance();

        tvProfileName = findViewById(R.id.tvProfileName);
        tvProfileMatric = findViewById(R.id.tvProfileMatric);
        tvProfileEmail = findViewById(R.id.tvProfileEmail);
        tvProfileProgramme = findViewById(R.id.tvProfileProgramme);
        tvProfileStatus = findViewById(R.id.tvProfileStatus);

        Button btnBackProfile = findViewById(R.id.btnBackProfile);
        Button btnAcademicPerformance = findViewById(R.id.btnAcademicPerformance);
        Button btnLogout = findViewById(R.id.btnLogout);
        btnRetryProfile = findViewById(R.id.btnRetryProfile);

        btnBackProfile.setOnClickListener(v -> finish());
        btnRetryProfile.setOnClickListener(v -> loadStudentProfile());
        btnAcademicPerformance.setOnClickListener(v -> {
            if (mAuth.getCurrentUser() == null) {
                returnToLogin();
                return;
            }
            startActivity(new Intent(this, AcademicPerformanceActivity.class));
        });
        btnLogout.setOnClickListener(v -> confirmLogout());
    }

    @Override
    protected void onResume() {
        super.onResume();
        loadStudentProfile();
    }

    private void loadStudentProfile() {
        FirebaseUser user = mAuth.getCurrentUser();

        if (user == null) {
            returnToLogin();
            return;
        }

        String uid = user.getUid();

        // Clear the displayed values before fetching the signed-in user's profile.
        tvProfileName.setText("Student");
        tvProfileMatric.setText("—");
        tvProfileEmail.setText("—");
        tvProfileProgramme.setText("—");
        tvProfileStatus.setText("Loading student details...");
        tvProfileStatus.setVisibility(View.VISIBLE);
        btnRetryProfile.setVisibility(View.GONE);

        db.collection("users").document(uid).get()
                .addOnSuccessListener(this, document -> {
                    FirebaseUser current = mAuth.getCurrentUser();
                    if (current == null || !uid.equals(current.getUid())) return;

                    if (!document.exists()) {
                        showLoadError("Student profile not found.");
                        return;
                    }

                    tvProfileName.setText(valueOrDefault(document.getString("fullName"), "Student"));
                    tvProfileMatric.setText(valueOrDefault(document.getString("matricNumber"), "—"));
                    // The email in Firebase Authentication is the sign-in email.
                    tvProfileEmail.setText(valueOrDefault(current.getEmail(),
                            valueOrDefault(document.getString("email"), "—")));
                    tvProfileProgramme.setText(valueOrDefault(document.getString("programme"), "—"));
                    tvProfileStatus.setVisibility(View.GONE);
                })
                .addOnFailureListener(this, e -> {
                    FirebaseUser current = mAuth.getCurrentUser();
                    if (current == null || !uid.equals(current.getUid())) return;
                    Log.e("ProfileActivity", "Profile loading failed", e);
                    showLoadError("Unable to load your profile. Please try again.");
                });
    }

    private String valueOrDefault(String value, String fallback) {
        return value == null || value.trim().isEmpty() ? fallback : value;
    }

    private void showLoadError(String message) {
        tvProfileStatus.setText(message);
        tvProfileStatus.setVisibility(View.VISIBLE);
        btnRetryProfile.setVisibility(View.VISIBLE);
    }

    private void confirmLogout() {
        new AlertDialog.Builder(this)
                .setTitle("Log out")
                .setMessage("Are you sure you want to log out?")
                .setNegativeButton("Cancel", null)
                .setPositiveButton("Log out", (dialog, which) -> {
                    AssignmentStore.beforeLogout(this);
                    mAuth.signOut();
                    Toast.makeText(this, "Logged out", Toast.LENGTH_SHORT).show();
                    returnToLogin();
                })
                .show();
    }

    private void returnToLogin() {
        Intent intent = new Intent(this, MainActivity.class);
        intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TASK);
        startActivity(intent);
        finish();
    }
}

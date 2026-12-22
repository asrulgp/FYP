package com.example.s_helper;

import android.os.Bundle;
import android.util.Patterns;
import android.util.Log;
import android.widget.ArrayAdapter;
import android.widget.Button;
import android.widget.EditText;
import android.widget.Spinner;
import android.widget.TextView;
import android.widget.Toast;

import androidx.appcompat.app.AppCompatActivity;
import androidx.core.graphics.Insets;
import androidx.core.view.ViewCompat;
import androidx.core.view.WindowInsetsCompat;

import com.google.firebase.auth.FirebaseAuth;
import com.google.firebase.auth.FirebaseAuthUserCollisionException;
import com.google.firebase.auth.FirebaseUser;
import com.google.firebase.firestore.FirebaseFirestore;
import com.google.firebase.firestore.FieldValue;
import com.google.firebase.firestore.Source;

import java.util.HashMap;
import java.util.Map;

public class RegisterActivity extends AppCompatActivity {

    EditText etFullName, etMatricNumber, etStudentEmail;
    EditText etPassword, etConfirmPassword;
    Spinner spinnerProgramme;
    Button btnRegister;
    TextView tvLogin;

    private FirebaseAuth mAuth;
    private FirebaseFirestore db;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_register);

        ViewCompat.setOnApplyWindowInsetsListener(
                findViewById(R.id.main), (v, insets) -> {

                    Insets systemBars = insets.getInsets(
                            WindowInsetsCompat.Type.systemBars());

                    v.setPadding(systemBars.left, systemBars.top,
                            systemBars.right, systemBars.bottom);

                    return insets;
                });

        // Initialize Firebase
        mAuth = FirebaseAuth.getInstance();
        db = FirebaseFirestore.getInstance();

        // Connect to XML
        etFullName = findViewById(R.id.etFullName);
        etMatricNumber = findViewById(R.id.etMatricNumber);
        etStudentEmail = findViewById(R.id.etStudentEmail);
        etPassword = findViewById(R.id.etPassword);
        etConfirmPassword = findViewById(R.id.etConfirmPassword);
        spinnerProgramme = findViewById(R.id.spinnerProgramme);
        btnRegister = findViewById(R.id.btnRegister);
        tvLogin = findViewById(R.id.tvLogin);

        // Programme options
        String[] programme = {
                "Select Programme",
                "Diploma Kejuruteraan Elektrik",
                "Diploma Kejuruteraan Elektrik dan Elektronik",
                "Diploma Teknologi Maklumat",
                "Diploma Pengajian Perniagaan",
                "Diploma Sains Kesetiausahaan"
        };

        ArrayAdapter<String> adapter = new ArrayAdapter<>(
                this,
                android.R.layout.simple_spinner_item,
                programme);

        adapter.setDropDownViewResource(
                android.R.layout.simple_spinner_dropdown_item);

        spinnerProgramme.setAdapter(adapter);

        // Register button
        btnRegister.setOnClickListener(v -> registerUser());

        // Return to login
        tvLogin.setOnClickListener(v -> finish());
    }

    private void registerUser() {

        String name = etFullName.getText().toString().trim();
        String matric = etMatricNumber.getText().toString().trim();
        String email = etStudentEmail.getText().toString().trim();
        String password = etPassword.getText().toString();
        String confirm = etConfirmPassword.getText().toString();

        // Input validation
        if (name.isEmpty()) {
            etFullName.setError("Enter your name");
            return;
        }

        if (matric.isEmpty()) {
            etMatricNumber.setError("Enter matric number");
            return;
        }

        if (spinnerProgramme.getSelectedItemPosition() == 0) {
            showMessage("Select your programme");
            return;
        }

        if (email.isEmpty()) {
            etStudentEmail.setError("Enter your email");
            return;
        }

        if (!Patterns.EMAIL_ADDRESS.matcher(email).matches()) {
            etStudentEmail.setError("Enter a valid email");
            return;
        }

        if (password.length() < 6) {
            etPassword.setError("Minimum 6 characters");
            return;
        }

        if (!password.equals(confirm)) {
            etConfirmPassword.setError("Passwords do not match");
            return;
        }

        String programme = spinnerProgramme
                .getSelectedItem().toString();

        // Prepare student data
        Map<String, Object> student = new HashMap<>();

        student.put("fullName", name);
        student.put("matricNumber", matric);
        student.put("programme", programme);
        student.put("email", email);
        student.put("createdAt", FieldValue.serverTimestamp());

        setBusy(true);

        // Create Firebase Authentication account
        mAuth.createUserWithEmailAndPassword(email, password)
                .addOnCompleteListener(this, task -> {

                    if (task.isSuccessful()) {

                        FirebaseUser user = mAuth.getCurrentUser();

                        if (user != null) {
                            saveStudentProfile(user, student);
                        } else {
                            setBusy(false);
                            showMessage("Unable to access account.");
                        }

                    } else if (task.getException()
                            instanceof FirebaseAuthUserCollisionException) {

                        // Recover an incomplete registration
                        recoverRegistration(email, password, student);

                    } else {

                        setBusy(false);

                        Log.e("Registration",
                                "Authentication failed",
                                task.getException());

                        showMessage("Registration failed. Please try again.");
                    }
                });
    }

    private void saveStudentProfile(
            FirebaseUser user,
            Map<String, Object> student) {

        String userId = user.getUid();

        // Save student details in Firestore
        db.collection("users")
                .document(userId)
                .set(student)
                .addOnCompleteListener(this, task -> {

                    mAuth.signOut();
                    setBusy(false);

                    if (task.isSuccessful()) {

                        showMessage("Registration successful. Please log in.");

                        finish();

                    } else {

                        Log.e("Registration",
                                "Profile saving failed",
                                task.getException());

                        showMessage(
                                "Account created, but profile was not saved. "
                                        + "Try registering again using the same email and password."
                        );
                    }
                });
    }

    private void recoverRegistration(
            String email,
            String password,
            Map<String, Object> student) {

        mAuth.signInWithEmailAndPassword(email, password)
                .addOnCompleteListener(this, task -> {

                    FirebaseUser user = mAuth.getCurrentUser();

                    if (!task.isSuccessful() || user == null) {

                        mAuth.signOut();
                        setBusy(false);

                        showMessage(
                                "Registration failed. "
                                        + "If you already have an account, log in."
                        );

                        return;
                    }

                    db.collection("users")
                            .document(user.getUid())
                            .get(Source.SERVER)
                            .addOnCompleteListener(this, profileTask -> {

                                if (!profileTask.isSuccessful()
                                        || profileTask.getResult() == null) {

                                    mAuth.signOut();
                                    setBusy(false);
                                    showMessage("Unable to check student profile.");

                                    return;
                                }

                                if (profileTask.getResult().exists()) {

                                    mAuth.signOut();
                                    setBusy(false);
                                    showMessage("Account already exists. Please log in.");

                                } else {

                                    saveStudentProfile(user, student);
                                }
                            });
                });
    }

    private void setBusy(boolean busy) {

        btnRegister.setEnabled(!busy);
        tvLogin.setEnabled(!busy);

        if (busy) {
            btnRegister.setText("Registering...");
        } else {
            btnRegister.setText("Register");
        }
    }

    private void showMessage(String message) {
        Toast.makeText(this, message, Toast.LENGTH_LONG).show();
    }
}
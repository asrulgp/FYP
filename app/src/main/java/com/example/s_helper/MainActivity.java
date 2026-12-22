package com.example.s_helper;

import android.os.Bundle;
import android.content.Intent;
import android.util.Patterns;
import android.widget.Button;
import android.widget.EditText;
import android.widget.TextView;
import android.widget.Toast;

import androidx.appcompat.app.AppCompatActivity;
import androidx.core.graphics.Insets;
import androidx.core.view.ViewCompat;
import androidx.core.view.WindowCompat;
import androidx.core.view.WindowInsetsCompat;

import com.google.firebase.auth.FirebaseAuth;
import com.google.firebase.auth.FirebaseUser;
import com.google.firebase.firestore.FirebaseFirestore;
import com.google.firebase.firestore.Source;

public class MainActivity extends AppCompatActivity {

    EditText etEmail, etPassword;
    Button btnLogin;
    TextView tvRegister, tvForgotPassword;

    private FirebaseAuth mAuth;
    private FirebaseFirestore db;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        WindowCompat.enableEdgeToEdge(getWindow());
        setContentView(R.layout.activity_main);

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
        etEmail = findViewById(R.id.etEmail);
        etPassword = findViewById(R.id.etPassword);
        btnLogin = findViewById(R.id.btnLogin);
        tvRegister = findViewById(R.id.tvRegister);
        tvForgotPassword = findViewById(R.id.tvForgotPassword);

        etEmail.setHint("Student email");

        // Login button
        btnLogin.setOnClickListener(v -> loginUser());

        // Open registration page
        tvRegister.setOnClickListener(v -> {
            Intent intent = new Intent(
                    MainActivity.this,
                    RegisterActivity.class);

            startActivity(intent);
        });

        // Forgot password
        tvForgotPassword.setOnClickListener(v -> resetPassword());
    }

    private void loginUser() {

        String email = etEmail.getText().toString().trim();
        String password = etPassword.getText().toString();

        if (email.isEmpty()) {
            etEmail.setError("Enter your student email");
            return;
        }

        if (!Patterns.EMAIL_ADDRESS.matcher(email).matches()) {
            etEmail.setError("Enter a valid email");
            return;
        }

        if (password.isEmpty()) {
            etPassword.setError("Enter your password");
            return;
        }

        setBusy(true);
        btnLogin.setText("Logging in...");

        mAuth.signInWithEmailAndPassword(email, password)
                .addOnCompleteListener(this, task -> {

                    if (!task.isSuccessful()) {

                        setBusy(false);

                        showMessage("Login failed. Check your email and password.");

                        return;
                    }

                    FirebaseUser user = mAuth.getCurrentUser();

                    if (user == null) {
                        setBusy(false);
                        showMessage("Unable to access account.");
                        return;
                    }

                    // Check student profile in Firestore
                    db.collection("users")
                            .document(user.getUid())
                            .get(Source.SERVER)
                            .addOnCompleteListener(this, profileTask -> {

                                setBusy(false);

                                if (profileTask.isSuccessful()
                                        && profileTask.getResult() != null
                                        && profileTask.getResult().exists()) {

                                    showMessage("Login successful");

                                    Intent intent = new Intent(
                                            MainActivity.this,
                                            HomeActivity.class);

                                    startActivity(intent);
                                    finish();

                                } else {

                                    mAuth.signOut();

                                    showMessage(
                                            "Unable to load student profile. "
                                                    + "Check your connection or complete registration."
                                    );
                                }
                            });
                });
    }

    private void resetPassword() {

        String email = etEmail.getText().toString().trim();

        if (email.isEmpty()) {
            etEmail.setError("Enter your registered email");
            return;
        }

        if (!Patterns.EMAIL_ADDRESS.matcher(email).matches()) {
            etEmail.setError("Enter a valid email");
            return;
        }

        setBusy(true);

        mAuth.sendPasswordResetEmail(email)
                .addOnCompleteListener(this, task -> {

                    setBusy(false);

                    if (task.isSuccessful()) {
                        showMessage(
                                "If the account exists, a password reset email has been sent."
                        );
                    } else {
                        showMessage("Unable to send reset email. Try again.");
                    }
                });
    }

    private void setBusy(boolean busy) {

        btnLogin.setEnabled(!busy);
        tvRegister.setEnabled(!busy);
        tvForgotPassword.setEnabled(!busy);

        if (!busy) {
            btnLogin.setText("Login");
        }
    }

    private void showMessage(String message) {
        Toast.makeText(this, message, Toast.LENGTH_LONG).show();
    }
}

package com.example.s_helper;

import android.os.Bundle;
import android.view.View;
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

public class RegisterActivity extends AppCompatActivity {

    EditText etFullName, etMatricNumber, etStudentEmail;
    EditText etPassword, etConfirmPassword;
    Spinner spinnerProgramme;
    Button btnRegister;
    TextView tvLogin;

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
        btnRegister.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {

                String name = etFullName.getText().toString().trim();
                String matric = etMatricNumber.getText().toString().trim();
                String email = etStudentEmail.getText().toString().trim();
                String password = etPassword.getText().toString();
                String confirm = etConfirmPassword.getText().toString();

                if (name.isEmpty()) {
                    etFullName.setError("Enter your name");
                }
                else if (matric.isEmpty()) {
                    etMatricNumber.setError("Enter matric number");
                }
                else if (spinnerProgramme.getSelectedItemPosition() == 0) {
                    Toast.makeText(RegisterActivity.this,
                            "Select your programme",
                            Toast.LENGTH_SHORT).show();
                }
                else if (email.isEmpty()) {
                    etStudentEmail.setError("Enter your email");
                }
                else if (password.length() < 6) {
                    etPassword.setError("Minimum 6 characters");
                }
                else if (!password.equals(confirm)) {
                    etConfirmPassword.setError("Passwords do not match");
                }
                else {
                    Toast.makeText(RegisterActivity.this,
                            "Registration details are valid",
                            Toast.LENGTH_SHORT).show();
                }
            }
        });

        // Back to login
        tvLogin.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                finish();
            }
        });
    }
}


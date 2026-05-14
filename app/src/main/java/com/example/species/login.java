package com.example.species;

import android.content.Intent;
import android.os.Bundle;
import android.view.WindowManager;
import android.widget.Toast;
import android.view.View;

import androidx.activity.EdgeToEdge;
import androidx.appcompat.app.AppCompatActivity;
import androidx.core.graphics.Insets;
import androidx.core.view.ViewCompat;
import androidx.core.view.WindowInsetsCompat;

import com.google.android.material.dialog.MaterialAlertDialogBuilder;
import com.google.android.material.button.MaterialButton;
import com.google.android.material.textfield.TextInputEditText;
import com.google.firebase.auth.FirebaseAuth;

public class login extends AppCompatActivity {
    private TextInputEditText etEmail;
    private TextInputEditText etPassword;
    private MaterialButton btnSignIn;
    private MaterialButton btnCreateAccount;
    private AuthManager authManager;
    private View loadingOverlay;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        EdgeToEdge.enable(this);
        setContentView(R.layout.activity_login);
        
        // Edge-to-edge: pad for nav/status bars and lift content above the IME when typing.
        ViewCompat.setOnApplyWindowInsetsListener(findViewById(R.id.main), (v, insets) -> {
            Insets systemBars = insets.getInsets(WindowInsetsCompat.Type.systemBars());
            Insets imeInsets = insets.getInsets(WindowInsetsCompat.Type.ime());
            int bottom = Math.max(systemBars.bottom, imeInsets.bottom);
            v.setPadding(systemBars.left, systemBars.top, systemBars.right, bottom);
            return insets;
        });
        
        // Soft keyboard adjustment
        getWindow().setSoftInputMode(WindowManager.LayoutParams.SOFT_INPUT_ADJUST_RESIZE);

        // Initialize views
        etEmail = findViewById(R.id.etEmail);
        etPassword = findViewById(R.id.etPassword);
        btnSignIn = findViewById(R.id.btnSignIn);
        btnCreateAccount = findViewById(R.id.btnCreateAccount);
        loadingOverlay = findViewById(R.id.loadingOverlay);
        authManager = new AuthManager(this);
        View tvForgotPassword = findViewById(R.id.tvForgotPassword);

        // Sign In button click listener
        btnSignIn.setOnClickListener(v -> {
            String rawEmail = etEmail.getText().toString();
            String email = AuthManager.normalizeEmailInput(rawEmail);
            String password = AuthManager.normalizePasswordInput(rawEmail, etPassword.getText().toString());

            if (email.isEmpty() || password.isEmpty()) {
                Toast.makeText(this, "Please fill in all fields", Toast.LENGTH_SHORT).show();
            } else {
                setLoading(true);
                authManager.signIn(email, password, new AuthManager.AuthCallback() {
                    @Override
                    public void onSuccess(User user) {
                        setLoading(false);
                        Intent intent = new Intent(
                                login.this,
                                UserRoles.canManageSpecies(user.getRole()) ? AdminPanel.class : dashboard.class
                        );
                        startActivity(intent);
                        finish();
                    }

                    @Override
                    public void onError(String message) {
                        setLoading(false);
                        Toast.makeText(login.this, message, Toast.LENGTH_SHORT).show();
                    }
                });
            }
        });

        // Create Account button click listener
        btnCreateAccount.setOnClickListener(v -> {
            // Navigate to sign up activity
            Intent intent = new Intent(login.this, signup.class);
            startActivity(intent);
        });

        if (tvForgotPassword != null) {
            tvForgotPassword.setOnClickListener(v -> showForgotPasswordDialog());
        }
    }

    private void showForgotPasswordDialog() {
        if (!NetworkAvailability.isOnline(this)) {
            UiMessages.show(this, "Internet connection is required to reset password.");
            return;
        }
        if (!FirebaseAvailability.isConfigured(this)) {
            UiMessages.show(this, "Firebase is not configured on this build.");
            return;
        }

        View content = getLayoutInflater().inflate(R.layout.dialog_forgot_password, null, false);
        TextInputEditText etReset = content.findViewById(R.id.etResetEmail);
        if (etReset != null && etEmail != null && etEmail.getText() != null) {
            String cur = etEmail.getText().toString();
            if (cur != null && !cur.trim().isEmpty()) {
                etReset.setText(cur.trim());
            }
        }

        new MaterialAlertDialogBuilder(this, R.style.Theme_Species_RoundedDialog)
                .setView(content)
                .setNegativeButton("Cancel", (d, w) -> d.dismiss())
                .setPositiveButton("Send link", (d, w) -> {
                    String raw = etReset != null && etReset.getText() != null ? etReset.getText().toString() : "";
                    String email = AuthManager.normalizeEmailInput(raw);
                    if (email == null || email.trim().isEmpty()) {
                        UiMessages.show(this, "Please enter your email address.");
                        return;
                    }
                    // Do not allow using the reserved admin alias here.
                    if (AuthManager.ADMIN_CANONICAL_EMAIL.equalsIgnoreCase(email.trim())
                            || AuthManager.ADMIN_USERNAME.equalsIgnoreCase(raw.trim())) {
                        UiMessages.show(this, "Password reset is not available for the admin alias.");
                        return;
                    }
                    FirebaseAuth.getInstance()
                            .sendPasswordResetEmail(email.trim())
                            .addOnSuccessListener(unused ->
                                    UiMessages.show(this, "Reset link sent. Check your email inbox."))
                            .addOnFailureListener(e ->
                                    UiMessages.show(this, e.getLocalizedMessage() != null
                                            ? e.getLocalizedMessage()
                                            : "Unable to send reset email right now."));
                })
                .show();
    }

    private void setLoading(boolean loading) {
        if (loadingOverlay != null) {
            loadingOverlay.setVisibility(loading ? View.VISIBLE : View.GONE);
        }
        if (btnSignIn != null) btnSignIn.setEnabled(!loading);
        if (btnCreateAccount != null) btnCreateAccount.setEnabled(!loading);
        if (etEmail != null) etEmail.setEnabled(!loading);
        if (etPassword != null) etPassword.setEnabled(!loading);
    }
}
package com.example.species;

import android.content.Intent;
import android.os.Bundle;
import android.view.View;
import android.widget.TextView;

import androidx.activity.EdgeToEdge;
import androidx.appcompat.app.AppCompatActivity;
import androidx.core.graphics.Insets;
import androidx.core.view.ViewCompat;
import androidx.core.view.WindowInsetsCompat;

import com.google.android.material.button.MaterialButton;
import com.google.firebase.auth.FirebaseAuth;

public class SettingsActivity extends AppCompatActivity {

    private SessionManager sessionManager;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        EdgeToEdge.enable(this);
        setContentView(R.layout.activity_settings);

        if (getSupportActionBar() != null) getSupportActionBar().hide();

        ViewCompat.setOnApplyWindowInsetsListener(findViewById(R.id.main), (v, insets) -> {
            Insets systemBars = insets.getInsets(WindowInsetsCompat.Type.systemBars());
            v.setPadding(systemBars.left, systemBars.top, systemBars.right, systemBars.bottom);
            return insets;
        });

        sessionManager = new SessionManager(this);

        bindAccount();
        bindActions();
    }

    @Override
    protected void onResume() {
        super.onResume();
        bindAccount();
    }

    private void bindAccount() {
        TextView tvName = findViewById(R.id.tvSettingsName);
        TextView tvEmail = findViewById(R.id.tvSettingsEmail);
        TextView tvRole = findViewById(R.id.tvSettingsRole);

        String name = sessionManager.getDisplayName();
        String email = sessionManager.getEmail();
        String role = sessionManager.getRole();

        if (tvName != null) tvName.setText(name != null ? name : "");
        if (tvEmail != null) {
            tvEmail.setText(email != null ? email : "");
            tvEmail.setVisibility(email != null && !email.trim().isEmpty() ? View.VISIBLE : View.GONE);
        }
        if (tvRole != null) {
            if (UserRoles.canManageSpecies(role)) {
                tvRole.setText("ADMIN");
                tvRole.setBackgroundResource(R.drawable.bg_role_badge_admin);
                tvRole.setTextColor(getColor(R.color.white));
            } else {
                tvRole.setText("USER");
                tvRole.setBackgroundResource(R.drawable.bg_role_badge_user);
                tvRole.setTextColor(getColor(R.color.warning_text));
            }
        }
    }

    private void bindActions() {
        MaterialButton btnAbout = findViewById(R.id.btnSettingsAbout);
        MaterialButton btnDev = findViewById(R.id.btnSettingsDeveloper);
        MaterialButton btnLogout = findViewById(R.id.btnSettingsLogout);

        View btnBack = findViewById(R.id.btnBackSettings);
        if (btnBack != null) {
            btnBack.setOnClickListener(v -> {
                finish();
                overridePendingTransition(R.anim.shared_axis_x_pop_enter, R.anim.shared_axis_x_pop_exit);
            });
        }

        if (btnAbout != null) {
            btnAbout.setOnClickListener(v -> startActivity(new Intent(this, about.class)));
        }
        if (btnDev != null) {
            btnDev.setOnClickListener(v -> startActivity(new Intent(this, developer.class)));
        }
        if (btnLogout != null) {
            btnLogout.setOnClickListener(v -> {
                try {
                    FirebaseAuth.getInstance().signOut();
                } catch (Exception ignored) {
                }
                sessionManager.clearSession();
                Intent intent = new Intent(this, login.class);
                intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TASK);
                startActivity(intent);
                overridePendingTransition(R.anim.shared_axis_x_pop_enter, R.anim.shared_axis_x_pop_exit);
                finish();
            });
        }
    }
}


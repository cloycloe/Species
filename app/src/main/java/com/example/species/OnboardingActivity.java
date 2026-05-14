package com.example.species;

import android.content.Intent;
import android.content.SharedPreferences;
import android.os.Bundle;
import androidx.activity.EdgeToEdge;
import androidx.appcompat.app.AppCompatActivity;
import androidx.core.graphics.Insets;
import androidx.core.view.ViewCompat;
import androidx.core.view.WindowInsetsCompat;
import androidx.viewpager2.widget.ViewPager2;

public class OnboardingActivity extends AppCompatActivity {
    private static final String PREFS = "species_prefs";
    private static final String KEY_ONBOARDING_SEEN = "onboarding_seen";
    private static final String KEY_ONBOARDING_VERSION = "onboarding_version";
    private static final int CURRENT_ONBOARDING_VERSION = 2;

    private ViewPager2 pager;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        EdgeToEdge.enable(this);
        setContentView(R.layout.activity_onboarding);
        overridePendingTransition(R.anim.onboarding_enter, R.anim.onboarding_next_exit);

        ViewCompat.setOnApplyWindowInsetsListener(findViewById(R.id.main), (v, insets) -> {
            Insets systemBars = insets.getInsets(WindowInsetsCompat.Type.systemBars());
            v.setPadding(systemBars.left, systemBars.top, systemBars.right, 0);
            return insets;
        });

        pager = findViewById(R.id.pagerOnboarding);

        OnboardingPagerAdapter.Page[] pages = new OnboardingPagerAdapter.Page[]{
                new OnboardingPagerAdapter.Page(
                        R.drawable.onboarding,
                        "Welcome to HamiTrekScan",
                        "Scan species, save records, and map observations in Mt. Hamiguitan.",
                        "Works offline for scanning"
                ),
                new OnboardingPagerAdapter.Page(
                        R.drawable.onboarding2,
                        "Capture and document",
                        "Use Capture/Document to record species details, notes, and optional photo + location.",
                        "Captures sync to your account when online"
                ),
                new OnboardingPagerAdapter.Page(
                        R.drawable.onboarding3,
                        "Maps and historical records",
                        "View your scan pins and explore historical observation points with filters.",
                        "Get started when you’re ready"
                )
        };

        if (pager != null) {
            pager.setAdapter(new OnboardingPagerAdapter(pages, new OnboardingPagerAdapter.ActionsListener() {
                @Override
                public void onNextClick() {
                    int idx = pager.getCurrentItem();
                    if (idx >= pages.length - 1) {
                        finishOnboarding();
                    } else {
                        pager.setCurrentItem(idx + 1, true);
                    }
                }

                @Override
                public void onSkipClick() {
                    finishOnboarding();
                }
            }));
        }
    }

    private void finishOnboarding() {
        markSeen();
        Intent intent = new Intent(OnboardingActivity.this, login.class);
        startActivity(intent);
        overridePendingTransition(R.anim.onboarding_next_enter, R.anim.onboarding_next_exit);
        finish();
    }

    private void markSeen() {
        SharedPreferences sp = getSharedPreferences(PREFS, MODE_PRIVATE);
        sp.edit()
                .putBoolean(KEY_ONBOARDING_SEEN, true)
                .putInt(KEY_ONBOARDING_VERSION, CURRENT_ONBOARDING_VERSION)
                .apply();
    }
}

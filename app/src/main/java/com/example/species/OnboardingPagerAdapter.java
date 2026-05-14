package com.example.species;

import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.ImageView;
import android.widget.TextView;

import androidx.annotation.DrawableRes;
import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.core.view.ViewCompat;
import androidx.core.view.WindowInsetsCompat;
import androidx.recyclerview.widget.RecyclerView;

import com.bumptech.glide.Glide;
import com.bumptech.glide.load.engine.DiskCacheStrategy;
import com.bumptech.glide.request.RequestOptions;
import com.google.android.material.button.MaterialButton;
import android.widget.LinearLayout;

public final class OnboardingPagerAdapter extends RecyclerView.Adapter<OnboardingPagerAdapter.VH> {

    public interface ActionsListener {
        void onNextClick();

        void onSkipClick();
    }

    public static final class Page {
        @DrawableRes public final int imageRes;
        @NonNull public final String title;
        @NonNull public final String subtitle;
        @NonNull public final String footnote;

        public Page(@DrawableRes int imageRes, @NonNull String title, @NonNull String subtitle, @NonNull String footnote) {
            this.imageRes = imageRes;
            this.title = title;
            this.subtitle = subtitle;
            this.footnote = footnote;
        }
    }

    private final Page[] pages;
    private final ActionsListener actions;
    private int lastBottomInsetPx = 0;

    public OnboardingPagerAdapter(@Nullable Page[] pages, @Nullable ActionsListener actions) {
        this.pages = pages != null ? pages : new Page[0];
        this.actions = actions;
    }

    @NonNull
    @Override
    public VH onCreateViewHolder(@NonNull ViewGroup parent, int viewType) {
        View v = LayoutInflater.from(parent.getContext()).inflate(R.layout.item_onboarding_page, parent, false);
        VH h = new VH(v);
        View sheet = v.findViewById(R.id.onboardingSheet);
        final int basePadBottom = sheet != null ? sheet.getPaddingBottom() : 0;
        if (sheet != null) {
            ViewCompat.setOnApplyWindowInsetsListener(sheet, (view, insets) -> {
                int bottom = insets.getInsets(WindowInsetsCompat.Type.systemBars()).bottom;
                lastBottomInsetPx = bottom;
                view.setPadding(
                        view.getPaddingLeft(),
                        view.getPaddingTop(),
                        view.getPaddingRight(),
                        // Add a tiny extra buffer so the CTA never touches the gesture bar.
                        basePadBottom + bottom + (int) (view.getResources().getDisplayMetrics().density * 6)
                );
                return insets;
            });
        }
        if (h.btnNext != null) {
            h.btnNext.setOnClickListener(v1 -> {
                if (actions != null) actions.onNextClick();
            });
        }
        if (h.btnSkip != null) {
            h.btnSkip.setOnClickListener(v12 -> {
                if (actions != null) actions.onSkipClick();
            });
        }
        return h;
    }

    @Override
    public void onViewAttachedToWindow(@NonNull VH holder) {
        super.onViewAttachedToWindow(holder);
        // Ensure insets are applied even when recycled/attached later.
        if (holder.sheet != null) {
            ViewCompat.requestApplyInsets(holder.sheet);
            // If insets haven't arrived yet, at least keep a minimal safe padding.
            if (lastBottomInsetPx == 0) {
                int extra = (int) (holder.sheet.getResources().getDisplayMetrics().density * 10);
                holder.sheet.setPadding(
                        holder.sheet.getPaddingLeft(),
                        holder.sheet.getPaddingTop(),
                        holder.sheet.getPaddingRight(),
                        holder.sheet.getPaddingBottom() + extra
                );
            }
        }
    }

    @Override
    public void onBindViewHolder(@NonNull VH h, int position) {
        Page p = pages[position];
        // Downsample large onboarding images to avoid swipe lag.
        int w = h.ivHero.getResources().getDisplayMetrics().widthPixels;
        int hPx = h.ivHero.getResources().getDisplayMetrics().heightPixels;
        Glide.with(h.ivHero)
                .load(p.imageRes)
                .apply(new RequestOptions()
                        .override(w, hPx)
                        .diskCacheStrategy(DiskCacheStrategy.RESOURCE))
                .centerCrop()
                .into(h.ivHero);

        // Preload next image to make swipe instant.
        if (position + 1 < pages.length) {
            Glide.with(h.ivHero)
                    .load(pages[position + 1].imageRes)
                    .apply(new RequestOptions()
                            .override(w, hPx)
                            .diskCacheStrategy(DiskCacheStrategy.RESOURCE))
                    .preload();
        }
        h.tvTitle.setText(p.title);
        h.tvSubtitle.setText(p.subtitle);
        h.tvFootnote.setText(p.footnote);

        if (h.dot0 != null) h.dot0.setSelected(position == 0);
        if (h.dot1 != null) h.dot1.setSelected(position == 1);
        if (h.dot2 != null) h.dot2.setSelected(position == 2);

        boolean last = position >= pages.length - 1;
        if (h.btnNext != null) {
            h.btnNext.setText(last ? "Get Started" : "Next");
        }
        if (h.btnSkip != null) {
            // Last page: center the CTA in the middle.
            h.btnSkip.setVisibility(last ? View.GONE : View.VISIBLE);
        }
        if (h.rowActions instanceof LinearLayout) {
            ((LinearLayout) h.rowActions).setGravity(last ? android.view.Gravity.CENTER : android.view.Gravity.CENTER_VERTICAL);
        }
        if (h.spacerActions != null) {
            // Hide the spacer on last page so the CTA can actually center.
            h.spacerActions.setVisibility(last ? View.GONE : View.VISIBLE);
        }

        int n = pages.length;
        if (h.dot2 != null) {
            h.dot2.setVisibility(n >= 3 ? View.VISIBLE : View.GONE);
        }
        if (h.dot1 != null) {
            h.dot1.setVisibility(n >= 2 ? View.VISIBLE : View.GONE);
        }
        if (h.dot0 != null) {
            h.dot0.setVisibility(n >= 1 ? View.VISIBLE : View.GONE);
        }
    }

    @Override
    public int getItemCount() {
        return pages.length;
    }

    static final class VH extends RecyclerView.ViewHolder {
        final ImageView ivHero;
        final TextView tvTitle;
        final TextView tvSubtitle;
        final TextView tvFootnote;
        final View sheet;
        final View dot0;
        final View dot1;
        final View dot2;
        final View rowActions;
        final View spacerActions;
        final MaterialButton btnNext;
        final MaterialButton btnSkip;

        VH(@NonNull View itemView) {
            super(itemView);
            ivHero = itemView.findViewById(R.id.ivHero);
            tvTitle = itemView.findViewById(R.id.tvTitle);
            tvSubtitle = itemView.findViewById(R.id.tvSubtitle);
            tvFootnote = itemView.findViewById(R.id.tvFootnote);
            sheet = itemView.findViewById(R.id.onboardingSheet);
            dot0 = itemView.findViewById(R.id.dot0);
            dot1 = itemView.findViewById(R.id.dot1);
            dot2 = itemView.findViewById(R.id.dot2);
            rowActions = itemView.findViewById(R.id.rowActions);
            spacerActions = itemView.findViewById(R.id.spacerActions);
            btnNext = itemView.findViewById(R.id.btnNext);
            btnSkip = itemView.findViewById(R.id.btnSkip);
        }
    }
}

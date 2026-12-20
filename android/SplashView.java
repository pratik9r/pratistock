package in.stocksathi.app;

import android.app.Activity;
import android.graphics.Color;
import android.graphics.Typeface;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.view.animation.DecelerateInterpolator;
import android.view.animation.OvershootInterpolator;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.ProgressBar;
import android.widget.TextView;

// Animated brand splash screen. It stays on top until the first data load finishes.
final class SplashView extends FrameLayout {
    private final Activity activity;
    private ProgressBar progressBar;
    private TextView percentView;
    private TextView stageView;
    private int shownProgress = 0;

    SplashView(Activity activity) {
        super(activity);
        this.activity = activity;
        setBackground(UiKit.gradientBg(UiKit.GRADIENT_SPLASH, activity, 0));
        setClickable(true);
        build();
    }

    private void build() {
        // Soft colour glows in the corners.
        addGlow(0x335B5BF5, 220, Gravity.TOP | Gravity.END, -60, -70);
        addGlow(0x2A22D3EE, 180, Gravity.BOTTOM | Gravity.START, -70, -60);
        addGlow(0x22A855F7, 150, Gravity.CENTER_HORIZONTAL, 0, -260);

        LinearLayout content = UiKit.vertical(activity);
        content.setGravity(Gravity.CENTER_HORIZONTAL);
        content.setPadding(UiKit.dp(activity, 28), UiKit.dp(activity, 24),
                UiKit.dp(activity, 28), UiKit.dp(activity, 26));
        FrameLayout.LayoutParams contentParams = new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT);
        content.setLayoutParams(contentParams);

        View topSpacer = new View(activity);
        content.addView(topSpacer, UiKit.lpWeight(1, 0, 1.25f));

        // Logo mark.
        FrameLayout logoWrap = new FrameLayout(activity);
        LinearLayout.LayoutParams logoWrapParams = UiKit.lp(UiKit.dp(activity, 112), UiKit.dp(activity, 112));
        logoWrap.setLayoutParams(logoWrapParams);

        View glow = new View(activity);
        glow.setBackground(UiKit.circleBg(0x224F46E5, activity));
        logoWrap.addView(glow, new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));

        TextView logo = UiKit.display(activity, "P", 46, Color.WHITE);
        logo.setGravity(Gravity.CENTER);
        logo.setBackground(UiKit.gradientBg(
                new int[]{0xFF4F46E5, 0xFF7C3AED, 0xFF22D3EE}, activity, 30));
        logo.setElevation(UiKit.dp(activity, 10));
        FrameLayout.LayoutParams logoParams = new FrameLayout.LayoutParams(
                UiKit.dp(activity, 88), UiKit.dp(activity, 88));
        logoParams.gravity = Gravity.CENTER;
        logoWrap.addView(logo, logoParams);

        // Small mint tick badge on the logo.
        TextView tick = UiKit.bold(activity, "▲", 11, 0xFF06251C);
        tick.setGravity(Gravity.CENTER);
        tick.setBackground(UiKit.circleBg(UiKit.ACCENT, activity));
        FrameLayout.LayoutParams tickParams = new FrameLayout.LayoutParams(
                UiKit.dp(activity, 28), UiKit.dp(activity, 28));
        tickParams.gravity = Gravity.BOTTOM | Gravity.END;
        tickParams.rightMargin = UiKit.dp(activity, 8);
        tickParams.bottomMargin = UiKit.dp(activity, 8);
        logoWrap.addView(tick, tickParams);

        content.addView(logoWrap);

        TextView title = UiKit.display(activity, "PratiStock", 34, Color.WHITE);
        title.setGravity(Gravity.CENTER);
        title.setLetterSpacing(0.01f);
        LinearLayout.LayoutParams titleParams = UiKit.lp(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        titleParams.topMargin = UiKit.dp(activity, 20);
        title.setLayoutParams(titleParams);
        content.addView(title);

        TextView tagline = UiKit.medium(activity, "Think like an institution.", 14.5f, 0xFFC7D2FE);
        tagline.setGravity(Gravity.CENTER);
        LinearLayout.LayoutParams taglineParams = UiKit.lp(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        taglineParams.topMargin = UiKit.dp(activity, 8);
        tagline.setLayoutParams(taglineParams);
        content.addView(tagline);

        // Feature chips.
        LinearLayout chips = UiKit.horizontal(activity);
        chips.setGravity(Gravity.CENTER_HORIZONTAL);
        LinearLayout.LayoutParams chipsParams = UiKit.lp(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        chipsParams.topMargin = UiKit.dp(activity, 18);
        chips.setLayoutParams(chipsParams);
        addChip(chips, "200 stocks");
        addChip(chips, "Live NSE");
        addChip(chips, "Institutional lens");
        content.addView(chips);

        View midSpacer = new View(activity);
        content.addView(midSpacer, UiKit.lpWeight(1, 0, 1f));

        // Loading card.
        LinearLayout loader = UiKit.vertical(activity);
        loader.setBackground(UiKit.strokeBg(0x33151E3A, 0x33FFFFFF, activity, 24, 1));
        int pad = UiKit.dp(activity, 18);
        loader.setPadding(pad, pad, pad, pad);
        LinearLayout.LayoutParams loaderParams = UiKit.lp(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        loader.setLayoutParams(loaderParams);

        LinearLayout topRow = UiKit.horizontal(activity);
        TextView label = UiKit.medium(activity, "LOADING MARKET DATA", 10, 0xFFA5B4FC);
        label.setLetterSpacing(0.14f);
        label.setLayoutParams(UiKit.lpWeight(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        topRow.addView(label);
        percentView = UiKit.display(activity, "0%", 15, UiKit.ACCENT);
        topRow.addView(percentView);
        loader.addView(topRow);

        progressBar = new ProgressBar(activity, null, android.R.attr.progressBarStyleHorizontal);
        progressBar.setMax(100);
        progressBar.setProgress(0);
        progressBar.setProgressTintList(android.content.res.ColorStateList.valueOf(UiKit.ACCENT));
        progressBar.setProgressBackgroundTintList(android.content.res.ColorStateList.valueOf(0x332A3763));
        LinearLayout.LayoutParams barParams = UiKit.lp(
                ViewGroup.LayoutParams.MATCH_PARENT, UiKit.dp(activity, 8));
        barParams.topMargin = UiKit.dp(activity, 12);
        progressBar.setLayoutParams(barParams);
        loader.addView(progressBar);

        stageView = UiKit.tv(activity, "Starting secure engine…", 12.5f, 0xFFE0E7FF, Typeface.NORMAL);
        LinearLayout.LayoutParams stageParams = UiKit.lp(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        stageParams.topMargin = UiKit.dp(activity, 10);
        stageView.setLayoutParams(stageParams);
        loader.addView(stageView);

        content.addView(loader);

        TextView foot = UiKit.tv(activity,
                "Paper trading · Real holdings review · Fingerprint lock",
                11, 0xFF8FA0D8, Typeface.NORMAL);
        foot.setGravity(Gravity.CENTER);
        LinearLayout.LayoutParams footParams = UiKit.lp(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        footParams.topMargin = UiKit.dp(activity, 16);
        foot.setLayoutParams(footParams);
        content.addView(foot);

        addView(content);

        // Entrance animation: logo pops, text and loader slide in.
        logoWrap.setAlpha(0f);
        logoWrap.setScaleX(0.6f);
        logoWrap.setScaleY(0.6f);
        logoWrap.animate().alpha(1f).scaleX(1f).scaleY(1f)
                .setDuration(650).setInterpolator(new OvershootInterpolator(1.4f)).start();

        title.setAlpha(0f);
        title.setTranslationY(UiKit.dp(activity, 16));
        title.animate().alpha(1f).translationY(0f).setStartDelay(180).setDuration(450)
                .setInterpolator(new DecelerateInterpolator()).start();

        tagline.setAlpha(0f);
        tagline.animate().alpha(1f).setStartDelay(300).setDuration(450).start();

        chips.setAlpha(0f);
        chips.animate().alpha(1f).setStartDelay(400).setDuration(450).start();

        loader.setAlpha(0f);
        loader.setTranslationY(UiKit.dp(activity, 24));
        loader.animate().alpha(1f).translationY(0f).setStartDelay(300).setDuration(500)
                .setInterpolator(new DecelerateInterpolator()).start();

        foot.setAlpha(0f);
        foot.animate().alpha(1f).setStartDelay(550).setDuration(500).start();

        // Gentle breathing glow on the logo ring.
        glow.animate().alpha(0.35f).setStartDelay(700).setDuration(1100)
                .setInterpolator(new DecelerateInterpolator())
                .withEndAction(() -> glow.animate().alpha(1f).setDuration(1100)
                        .withEndAction(() -> {
                            // One quiet pulse is enough. Keep the splash calm.
                        }).start())
                .start();
    }

    private void addGlow(int color, int sizeDp, int gravity, int offX, int offY) {
        View glow = new View(activity);
        glow.setBackground(UiKit.circleBg(color, activity));
        FrameLayout.LayoutParams params = new FrameLayout.LayoutParams(
                UiKit.dp(activity, sizeDp), UiKit.dp(activity, sizeDp));
        params.gravity = gravity;
        params.leftMargin = UiKit.dp(activity, offX);
        params.rightMargin = UiKit.dp(activity, offX);
        params.topMargin = UiKit.dp(activity, offY);
        params.bottomMargin = UiKit.dp(activity, offY);
        addView(glow, params);
    }

    private void addChip(LinearLayout row, String text) {
        TextView chip = UiKit.medium(activity, text, 10.5f, 0xFFE0E7FF);
        chip.setBackground(UiKit.strokeBg(0x26FFFFFF, 0x33FFFFFF, activity, 1000, 1));
        chip.setPadding(UiKit.dp(activity, 11), UiKit.dp(activity, 6),
                UiKit.dp(activity, 11), UiKit.dp(activity, 6));
        LinearLayout.LayoutParams params = UiKit.lp(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        params.leftMargin = UiKit.dp(activity, 4);
        params.rightMargin = UiKit.dp(activity, 4);
        chip.setLayoutParams(params);
        row.addView(chip);
    }

    void setProgress(int percent, String label) {
        int target = Math.max(0, Math.min(100, percent));
        if (target < shownProgress) return;
        shownProgress = target;
        progressBar.setProgress(target, true);
        percentView.setText(target + "%");
        if (label != null && !label.isEmpty()) stageView.setText(label);
    }

    void dismiss(Runnable onEnd) {
        animate().alpha(0f).scaleX(1.04f).scaleY(1.04f)
                .setDuration(380).setInterpolator(new DecelerateInterpolator())
                .withEndAction(() -> {
                    setVisibility(View.GONE);
                    setAlpha(1f);
                    setScaleX(1f);
                    setScaleY(1f);
                    if (onEnd != null) onEnd.run();
                }).start();
    }
}

package in.stocksathi.app;

import android.content.Context;
import android.content.Intent;
import android.content.res.ColorStateList;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.Drawable;
import android.graphics.drawable.GradientDrawable;
import android.graphics.drawable.RippleDrawable;
import android.net.Uri;
import android.text.TextUtils;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.view.animation.DecelerateInterpolator;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;

import org.json.JSONArray;
import org.json.JSONObject;

import java.text.NumberFormat;
import java.time.Instant;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.Locale;

final class UiKit {
    // PratiStock 2026 dark, vibrant theme.
    static final int BRAND = 0xFF6D7CFF;
    static final int BRAND_DARK = 0xFF0A1022;
    static final int BRAND_LIGHT = 0xFFA78BFA;
    static final int BG = 0xFF0A0F1E;
    static final int CARD = 0xFF131C34;
    static final int CARD_ALT = 0xFF1A2544;
    static final int INK = 0xFFF4F7FF;
    static final int MUTED = 0xFF8E9BBB;
    static final int LINE = 0xFF223055;
    static final int SOFT_BG = 0xFF1A2544;
    static final int ACCENT = 0xFF3DDC97;
    static final int ACCENT_DARK = 0xFF0E7A5A;
    static final int GOLD = 0xFFFFC857;
    static final int CYAN = 0xFF38BDF8;
    static final int VIOLET = 0xFFA78BFA;
    static final int GOOD = 0xFF34D399;
    static final int WARN = 0xFFFBBF24;
    static final int BAD = 0xFFFF6B81;
    static final int SOFT_GOOD = 0xFF0F3B33;
    static final int SOFT_WARN = 0xFF3B2F14;
    static final int SOFT_BAD = 0xFF3D1A26;
    static final int SOFT_NEUTRAL = 0xFF1E2945;

    static final int[] GRADIENT_BRAND = {0xFF312E81, 0xFF4F46E5, 0xFF7C3AED};
    static final int[] GRADIENT_SPLASH = {0xFF070B16, 0xFF101A3A, 0xFF2B1E6E};
    static final int[] GRADIENT_ACCENT = {0xFF0EA57A, 0xFF22C55E, 0xFF84CC16};

    private static final Locale IN_LOCALE = new Locale.Builder().setLanguage("en").setRegion("IN").build();
    private static final ZoneId IST = ZoneId.of("Asia/Kolkata");
    private static final DateTimeFormatter DATE_TIME =
            DateTimeFormatter.ofPattern("d MMM, h:mm a", Locale.ENGLISH).withZone(IST);
    private static final DateTimeFormatter DATE_ONLY =
            DateTimeFormatter.ofPattern("d MMM yyyy", Locale.ENGLISH).withZone(IST);

    private UiKit() {}

    static int dp(Context context, float value) {
        return Math.round(value * context.getResources().getDisplayMetrics().density);
    }

    static GradientDrawable roundBg(int color, Context context, float radiusDp) {
        GradientDrawable drawable = new GradientDrawable();
        drawable.setColor(color);
        drawable.setCornerRadius(dp(context, radiusDp));
        return drawable;
    }

    static GradientDrawable gradientBg(int[] colors, Context context, float radiusDp) {
        GradientDrawable drawable = new GradientDrawable(GradientDrawable.Orientation.TL_BR, colors);
        drawable.setCornerRadius(dp(context, radiusDp));
        return drawable;
    }

    static GradientDrawable strokeBg(int fill, int stroke, Context context, float radiusDp, float strokeDp) {
        GradientDrawable drawable = roundBg(fill, context, radiusDp);
        drawable.setStroke(Math.max(1, dp(context, strokeDp)), stroke);
        return drawable;
    }

    static GradientDrawable circleBg(int color, Context context) {
        GradientDrawable drawable = new GradientDrawable();
        drawable.setShape(GradientDrawable.OVAL);
        drawable.setColor(color);
        return drawable;
    }

    static void pressable(View view, Drawable content, int rippleColor) {
        view.setBackground(new RippleDrawable(ColorStateList.valueOf(rippleColor), content, null));
        view.setClickable(true);
        view.setFocusable(true);
    }

    static Drawable selectableItemBg(Context context) {
        TypedValue value = new TypedValue();
        context.getTheme().resolveAttribute(android.R.attr.selectableItemBackground, value, true);
        if (value.resourceId != 0) return context.getDrawable(value.resourceId);
        return roundBg(Color.TRANSPARENT, context, 0);
    }

    static TextView tv(Context context, CharSequence text, float sp, int color, int style) {
        TextView view = new TextView(context);
        view.setText(text);
        view.setTextSize(TypedValue.COMPLEX_UNIT_SP, sp);
        view.setTextColor(color);
        view.setTypeface(Typeface.create("sans-serif", style));
        view.setIncludeFontPadding(false);
        view.setLineSpacing(0f, 1.14f);
        return view;
    }

    static TextView medium(Context context, CharSequence text, float sp, int color) {
        TextView view = tv(context, text, sp, color, Typeface.NORMAL);
        view.setTypeface(Typeface.create("sans-serif-medium", Typeface.NORMAL));
        return view;
    }

    static TextView bold(Context context, CharSequence text, float sp, int color) {
        return tv(context, text, sp, color, Typeface.BOLD);
    }

    // Heavy display face for big numbers, hero titles and the splash screen.
    static TextView display(Context context, CharSequence text, float sp, int color) {
        TextView view = tv(context, text, sp, color, Typeface.NORMAL);
        view.setTypeface(Typeface.create("sans-serif-black", Typeface.NORMAL));
        return view;
    }

    static LinearLayout vertical(Context context) {
        LinearLayout layout = new LinearLayout(context);
        layout.setOrientation(LinearLayout.VERTICAL);
        return layout;
    }

    static LinearLayout horizontal(Context context) {
        LinearLayout layout = new LinearLayout(context);
        layout.setOrientation(LinearLayout.HORIZONTAL);
        layout.setGravity(Gravity.CENTER_VERTICAL);
        return layout;
    }

    static LinearLayout card(Context context) {
        LinearLayout card = vertical(context);
        card.setBackground(strokeBg(CARD, LINE, context, 22, 1));
        card.setElevation(dp(context, 2));
        int pad = dp(context, 16);
        card.setPadding(pad, pad, pad, pad);
        return card;
    }

    static LinearLayout.LayoutParams lp(int width, int height) {
        return new LinearLayout.LayoutParams(width, height);
    }

    static LinearLayout.LayoutParams lpWeight(int width, int height, float weight) {
        LinearLayout.LayoutParams params = new LinearLayout.LayoutParams(width, height);
        params.weight = weight;
        return params;
    }

    static void margins(View view, Context context, int leftDp, int topDp, int rightDp, int bottomDp) {
        ViewGroup.LayoutParams raw = view.getLayoutParams();
        if (raw instanceof ViewGroup.MarginLayoutParams) {
            ((ViewGroup.MarginLayoutParams) raw).setMargins(
                    dp(context, leftDp), dp(context, topDp), dp(context, rightDp), dp(context, bottomDp));
        }
        view.setLayoutParams(raw);
    }

    static View spacer(Context context, int heightDp) {
        View view = new View(context);
        view.setLayoutParams(lp(1, dp(context, heightDp)));
        return view;
    }

    static View hSpacer(Context context, int widthDp) {
        View view = new View(context);
        view.setLayoutParams(lp(dp(context, widthDp), 1));
        return view;
    }

    static View divider(Context context) {
        View view = new View(context);
        view.setBackgroundColor(LINE);
        view.setLayoutParams(lp(ViewGroup.LayoutParams.MATCH_PARENT, Math.max(1, dp(context, 1))));
        return view;
    }

    static TextView pill(Context context, CharSequence text, int textColor, int bgColor, float sp) {
        TextView view = medium(context, text, sp, textColor);
        view.setBackground(roundBg(bgColor, context, 1000));
        view.setPadding(dp(context, 10), dp(context, 5), dp(context, 10), dp(context, 5));
        view.setGravity(Gravity.CENTER);
        return view;
    }

    static TextView button(Context context, CharSequence text, int bgColor, int textColor) {
        TextView view = bold(context, text, 14, textColor);
        GradientDrawable bg = roundBg(bgColor, context, 1000);
        pressable(view, bg, 0x33FFFFFF);
        view.setPadding(dp(context, 22), dp(context, 13), dp(context, 22), dp(context, 13));
        view.setGravity(Gravity.CENTER);
        return view;
    }

    static TextView outlineButton(Context context, CharSequence text, int textColor, int strokeColor) {
        TextView view = bold(context, text, 13.5f, textColor);
        GradientDrawable bg = strokeBg(CARD_ALT, strokeColor, context, 1000, 1);
        pressable(view, bg, 0x33FFFFFF);
        view.setPadding(dp(context, 18), dp(context, 12), dp(context, 18), dp(context, 12));
        view.setGravity(Gravity.CENTER);
        return view;
    }

    // Smooth slide-up reveal for cards and tabs.
    static void animateIn(View view, int delayMs) {
        view.setAlpha(0f);
        view.setTranslationY(dp(view.getContext(), 18));
        view.animate()
                .alpha(1f)
                .translationY(0f)
                .setStartDelay(delayMs)
                .setDuration(360)
                .setInterpolator(new DecelerateInterpolator())
                .start();
    }

    static String fmtPrice(double value) {
        if (!Double.isFinite(value)) return "—";
        NumberFormat format = NumberFormat.getCurrencyInstance(IN_LOCALE);
        format.setMinimumFractionDigits(2);
        format.setMaximumFractionDigits(2);
        return format.format(value);
    }

    static String fmtTarget(double value) {
        if (!Double.isFinite(value)) return "—";
        NumberFormat format = NumberFormat.getCurrencyInstance(IN_LOCALE);
        format.setMinimumFractionDigits(0);
        format.setMaximumFractionDigits(0);
        return format.format(value);
    }

    static String fmtMoney(double value) {
        if (!Double.isFinite(value)) return "—";
        NumberFormat format = NumberFormat.getCurrencyInstance(IN_LOCALE);
        format.setMinimumFractionDigits(0);
        format.setMaximumFractionDigits(2);
        return format.format(value);
    }

    static String fmtSignedMoney(double value) {
        if (!Double.isFinite(value)) return "—";
        String sign = value > 0 ? "+" : value < 0 ? "-" : "";
        return sign + fmtTarget(Math.abs(value));
    }

    static String fmtQty(double value) {
        if (!Double.isFinite(value)) return "—";
        if (Math.abs(value - Math.rint(value)) < 0.0001) {
            return String.valueOf((long) Math.rint(value));
        }
        return String.format(Locale.US, "%.2f", value);
    }

    static String fmtChange(double value) {
        if (!Double.isFinite(value)) return "";
        String sign = value > 0 ? "+" : value < 0 ? "-" : "";
        return sign + fmtPrice(Math.abs(value));
    }

    static String fmtPct(double value) {
        if (!Double.isFinite(value)) return "—";
        return String.format(Locale.US, "%.2f%%", value);
    }

    static String fmtSignedPct(double value) {
        if (!Double.isFinite(value)) return "—";
        return (value > 0 ? "+" : "") + String.format(Locale.US, "%.1f%%", value);
    }

    static String fmtDateTime(String iso) {
        try {
            return DATE_TIME.format(Instant.parse(iso)) + " IST";
        } catch (Exception ignored) {
            return "date unavailable";
        }
    }

    static String fmtDate(String iso) {
        try {
            return DATE_ONLY.format(Instant.parse(iso));
        } catch (Exception ignored) {
            return "";
        }
    }

    static String fmtRelative(String iso) {
        if (TextUtils.isEmpty(iso)) return "";
        try {
            long diff = Math.max(0L, System.currentTimeMillis() - Instant.parse(iso).toEpochMilli());
            long minutes = diff / 60000L;
            if (minutes < 1) return "just now";
            if (minutes < 60) return minutes + " min ago";
            long hours = minutes / 60L;
            if (hours < 24) return hours + (hours == 1 ? " hour ago" : " hours ago");
            long days = hours / 24L;
            if (days <= 7) return days + (days == 1 ? " day ago" : " days ago");
            return fmtDate(iso);
        } catch (Exception ignored) {
            return "";
        }
    }

    static int verdictColor(String verdict) {
        if ("strong".equals(verdict)) return GOOD;
        if ("watch".equals(verdict)) return WARN;
        return BAD;
    }

    static int verdictSoft(String verdict) {
        if ("strong".equals(verdict)) return SOFT_GOOD;
        if ("watch".equals(verdict)) return SOFT_WARN;
        return SOFT_BAD;
    }

    static int statusColor(String status) {
        if ("good".equals(status)) return GOOD;
        if ("warn".equals(status)) return WARN;
        if ("bad".equals(status)) return BAD;
        return MUTED;
    }

    static int statusSoft(String status) {
        if ("good".equals(status)) return SOFT_GOOD;
        if ("warn".equals(status)) return SOFT_WARN;
        if ("bad".equals(status)) return SOFT_BAD;
        return SOFT_NEUTRAL;
    }

    static String statusSymbol(String status) {
        if ("good".equals(status)) return "✓";
        if ("warn".equals(status)) return "!";
        if ("bad".equals(status)) return "✕";
        return "–";
    }

    static int toneColor(String tone) {
        if ("positive".equals(tone)) return GOOD;
        if ("negative".equals(tone)) return BAD;
        return MUTED;
    }

    static int toneSoft(String tone) {
        if ("positive".equals(tone)) return SOFT_GOOD;
        if ("negative".equals(tone)) return SOFT_BAD;
        return SOFT_NEUTRAL;
    }

    static int toneToStatus(String tone) {
        if ("positive".equals(tone)) return GOOD;
        if ("negative".equals(tone)) return BAD;
        return MUTED;
    }

    static String capLabel(String cap) {
        if ("mid".equals(cap)) return "Midcap";
        if ("small".equals(cap)) return "Smallcap";
        return "Largecap";
    }

    static void openUrl(Context context, String url) {
        if (url == null) return;
        String trimmed = url.trim();
        if (!trimmed.startsWith("http://") && !trimmed.startsWith("https://")) return;
        try {
            Intent intent = new Intent(Intent.ACTION_VIEW, Uri.parse(trimmed));
            intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
            context.startActivity(intent);
        } catch (Exception ignored) {
            // No browser is available. Keep the app where it is.
        }
    }

    static void addSignals(Context context, LinearLayout parent, JSONArray signals) {
        if (signals == null) return;
        for (int i = 0; i < signals.length(); i++) {
            JSONObject signal = signals.optJSONObject(i);
            if (signal == null) continue;
            String status = signal.optString("status", "neutral");

            LinearLayout row = horizontal(context);
            row.setGravity(Gravity.TOP);
            LinearLayout.LayoutParams rowParams = lp(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            rowParams.topMargin = dp(context, 11);
            row.setLayoutParams(rowParams);

            TextView icon = bold(context, statusSymbol(status), 12, statusColor(status));
            icon.setBackground(circleBg(statusSoft(status), context));
            icon.setGravity(Gravity.CENTER);
            LinearLayout.LayoutParams iconParams = lp(dp(context, 26), dp(context, 26));
            iconParams.topMargin = dp(context, 1);
            iconParams.rightMargin = dp(context, 10);
            icon.setLayoutParams(iconParams);

            LinearLayout body = vertical(context);
            body.setLayoutParams(lpWeight(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));

            LinearLayout top = horizontal(context);
            TextView label = medium(context, signal.optString("label", "Check"), 13, INK);
            label.setLayoutParams(lpWeight(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
            String pts = signal.optInt("points", 0) + "/" + signal.optInt("maxPoints", 20) + " pts";
            TextView points = medium(context, pts, 11, MUTED);
            top.addView(label);
            top.addView(points);

            TextView text = tv(context, signal.optString("text", ""), 12, MUTED, Typeface.NORMAL);
            LinearLayout.LayoutParams textParams = lp(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            textParams.topMargin = dp(context, 3);
            text.setLayoutParams(textParams);

            body.addView(top);
            body.addView(text);

            row.addView(icon);
            row.addView(body);
            parent.addView(row);
        }
    }

    static ImageView iconView(Context context, int iconRes, int sizeDp, int tintColor) {
        ImageView image = new ImageView(context);
        image.setImageResource(iconRes);
        image.setColorFilter(tintColor);
        image.setScaleType(ImageView.ScaleType.FIT_CENTER);
        image.setLayoutParams(lp(dp(context, sizeDp), dp(context, sizeDp)));
        return image;
    }

    static TextView badgeScore(Context context, int score, String verdict, float sp) {
        TextView view = bold(context, String.valueOf(score), sp, verdictColor(verdict));
        view.setGravity(Gravity.CENTER);
        view.setBackground(circleBg(verdictSoft(verdict), context));
        return view;
    }
}

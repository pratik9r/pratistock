package in.stocksathi.app;

import android.app.Activity;
import android.graphics.Typeface;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.CompoundButton;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.Switch;
import android.widget.TextView;

import org.json.JSONArray;
import org.json.JSONObject;

// More tab: fingerprint setting, fast market news and the "how this works" guide.
final class MoreTab {
    interface Host {
        boolean isLockOn();
        void onLockToggleRequested(boolean wanted);
    }

    private final Activity activity;
    private final ScrollView scroll;
    private final LinearLayout content;
    private final LinearLayout newsContainer;
    private Switch lockSwitch;
    private TextView lockStatus;
    private boolean suppressSwitch;
    private Host host;

    MoreTab(Activity activity) {
        this.activity = activity;
        scroll = new ScrollView(activity);
        scroll.setBackgroundColor(UiKit.BG);
        scroll.setFillViewport(true);
        content = UiKit.vertical(activity);
        content.setPadding(UiKit.dp(activity, 14), UiKit.dp(activity, 12),
                UiKit.dp(activity, 14), UiKit.dp(activity, 28));
        scroll.addView(content, new ScrollView.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));

        buildSettings();
        newsContainer = UiKit.vertical(activity);
        LinearLayout.LayoutParams newsParams = UiKit.lp(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        newsParams.topMargin = UiKit.dp(activity, 16);
        newsContainer.setLayoutParams(newsParams);
        content.addView(newsContainer);
        buildAbout();
    }

    View getView() {
        return scroll;
    }

    void setHost(Host host) {
        this.host = host;
        if (lockSwitch != null) {
            suppressSwitch = true;
            lockSwitch.setChecked(host.isLockOn());
            suppressSwitch = false;
            updateLockStatus(host.isLockOn());
        }
    }

    void setLockChecked(boolean on) {
        if (lockSwitch == null) return;
        suppressSwitch = true;
        lockSwitch.setChecked(on);
        suppressSwitch = false;
        updateLockStatus(on);
    }

    private void updateLockStatus(boolean on) {
        if (lockStatus == null) return;
        lockStatus.setText(on
                ? "On. PratiStock asks for your fingerprint when it opens."
                : "Off. Turn it on to protect the app with your fingerprint.");
        lockStatus.setTextColor(on ? UiKit.GOOD : UiKit.MUTED);
    }

    private void buildSettings() {
        LinearLayout card = UiKit.card(activity);
        LinearLayout row = UiKit.horizontal(activity);

        LinearLayout text = UiKit.vertical(activity);
        text.setLayoutParams(UiKit.lpWeight(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        text.addView(UiKit.bold(activity, "Fingerprint lock", 15.5f, UiKit.INK));
        lockStatus = UiKit.tv(activity, "Off. Turn it on to protect the app with your fingerprint.",
                11.5f, UiKit.MUTED, Typeface.NORMAL);
        lockStatus.setLineSpacing(0f, 1.15f);
        LinearLayout.LayoutParams statusParams = UiKit.lp(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        statusParams.topMargin = UiKit.dp(activity, 4);
        statusParams.rightMargin = UiKit.dp(activity, 10);
        lockStatus.setLayoutParams(statusParams);
        text.addView(lockStatus);
        row.addView(text);

        lockSwitch = new Switch(activity);
        lockSwitch.setShowText(false);
        lockSwitch.setButtonTintList(android.content.res.ColorStateList.valueOf(UiKit.BRAND));
        lockSwitch.setOnCheckedChangeListener(new CompoundButton.OnCheckedChangeListener() {
            @Override
            public void onCheckedChanged(CompoundButton buttonView, boolean isChecked) {
                if (suppressSwitch) return;
                if (host != null) host.onLockToggleRequested(isChecked);
            }
        });
        row.addView(lockSwitch);
        card.addView(row);
        content.addView(card);
    }

    void renderMarketNews(JSONObject marketNews, JSONArray items) {
        newsContainer.removeAllViews();

        LinearLayout head = UiKit.horizontal(activity);
        TextView title = UiKit.bold(activity, "Market news", 20, UiKit.INK);
        title.setLayoutParams(UiKit.lpWeight(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        head.addView(title);
        head.addView(UiKit.pill(activity, "● Fast news", UiKit.GOOD, UiKit.SOFT_GOOD, 10.5f));
        newsContainer.addView(head);

        TextView sub = UiKit.tv(activity, "Fast headlines from the market. Updates every 60 seconds.",
                12, UiKit.MUTED, Typeface.NORMAL);
        LinearLayout.LayoutParams subParams = UiKit.lp(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        subParams.topMargin = UiKit.dp(activity, 5);
        sub.setLayoutParams(subParams);
        newsContainer.addView(sub);

        TextView updated = UiKit.tv(activity, newsUpdatedText(marketNews), 11.5f, UiKit.MUTED, Typeface.NORMAL);
        LinearLayout.LayoutParams updParams = UiKit.lp(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        updParams.topMargin = UiKit.dp(activity, 6);
        updated.setLayoutParams(updParams);
        newsContainer.addView(updated);

        String sources = newsSourcesText(marketNews);
        if (!sources.isEmpty()) {
            TextView sourceView = UiKit.tv(activity, sources, 11, UiKit.MUTED, Typeface.NORMAL);
            LinearLayout.LayoutParams srcParams = UiKit.lp(
                    ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            srcParams.topMargin = UiKit.dp(activity, 3);
            sourceView.setLayoutParams(srcParams);
            newsContainer.addView(sourceView);
        }

        String warning = newsWarning(marketNews);
        if (!warning.isEmpty()) {
            TextView banner = UiKit.tv(activity, warning, 12, 0xFFFDE68A, Typeface.NORMAL);
            banner.setBackground(UiKit.strokeBg(UiKit.SOFT_WARN, 0x55FBBF24, activity, 14, 1));
            banner.setPadding(UiKit.dp(activity, 12), UiKit.dp(activity, 10),
                    UiKit.dp(activity, 12), UiKit.dp(activity, 10));
            banner.setLineSpacing(0f, 1.14f);
            LinearLayout.LayoutParams bannerParams = UiKit.lp(
                    ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            bannerParams.topMargin = UiKit.dp(activity, 10);
            banner.setLayoutParams(bannerParams);
            newsContainer.addView(banner);
        }

        LinearLayout card = UiKit.card(activity);
        LinearLayout.LayoutParams cardParams = UiKit.lp(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        cardParams.topMargin = UiKit.dp(activity, 12);
        card.setLayoutParams(cardParams);

        if (items == null || items.length() == 0) {
            card.addView(UiKit.medium(activity, "No market headlines right now.", 14, UiKit.INK));
            TextView emptySub = UiKit.tv(activity,
                    "Check your internet connection and tap Refresh to try again.",
                    12, UiKit.MUTED, Typeface.NORMAL);
            LinearLayout.LayoutParams emptyParams = UiKit.lp(
                    ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            emptyParams.topMargin = UiKit.dp(activity, 6);
            emptySub.setLayoutParams(emptyParams);
            card.addView(emptySub);
        } else {
            int count = Math.min(30, items.length());
            for (int i = 0; i < count; i++) {
                JSONObject item = items.optJSONObject(i);
                if (item == null) continue;
                if (i > 0) {
                    View divider = UiKit.divider(activity);
                    LinearLayout.LayoutParams divParams = UiKit.lp(
                            ViewGroup.LayoutParams.MATCH_PARENT, Math.max(1, UiKit.dp(activity, 1)));
                    divParams.topMargin = UiKit.dp(activity, 12);
                    divider.setLayoutParams(divParams);
                    card.addView(divider);
                }
                LinearLayout row = newsRow(item);
                LinearLayout.LayoutParams rowParams = (LinearLayout.LayoutParams) row.getLayoutParams();
                rowParams.topMargin = i == 0 ? 0 : UiKit.dp(activity, 12);
                row.setLayoutParams(rowParams);
                card.addView(row);
            }
        }
        newsContainer.addView(card);

        TextView note = UiKit.tv(activity,
                "News tone is a simple keyword count on headlines, not a full reading of each article. "
                        + "Market headlines come from Economic Times, Mint and Google News RSS.",
                11, UiKit.MUTED, Typeface.NORMAL);
        note.setLineSpacing(0f, 1.18f);
        LinearLayout.LayoutParams noteParams = UiKit.lp(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        noteParams.topMargin = UiKit.dp(activity, 12);
        note.setLayoutParams(noteParams);
        newsContainer.addView(note);
    }

    private LinearLayout newsRow(JSONObject item) {
        LinearLayout row = UiKit.horizontal(activity);
        row.setGravity(Gravity.TOP);
        row.setLayoutParams(UiKit.lp(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));

        String tone = item.optString("tone", "neutral");
        View dot = new View(activity);
        dot.setBackground(UiKit.circleBg(UiKit.toneColor(tone), activity));
        LinearLayout.LayoutParams dotParams = UiKit.lp(UiKit.dp(activity, 8), UiKit.dp(activity, 8));
        dotParams.topMargin = UiKit.dp(activity, 4);
        dotParams.rightMargin = UiKit.dp(activity, 10);
        dot.setLayoutParams(dotParams);

        LinearLayout body = UiKit.vertical(activity);
        body.setLayoutParams(UiKit.lpWeight(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));

        TextView title = UiKit.medium(activity, item.optString("title", "Headline"), 13, UiKit.INK);
        title.setLineSpacing(0f, 1.12f);
        final String link = item.optString("link", "");
        if (link.startsWith("http://") || link.startsWith("https://")) {
            title.setOnClickListener(v -> UiKit.openUrl(activity, link));
        }
        body.addView(title);

        String meta = item.optString("source", "News");
        String relative = UiKit.fmtRelative(item.optString("publishedAt", ""));
        if (!relative.isEmpty()) meta += " · " + relative;
        TextView metaView = UiKit.tv(activity, meta, 11, UiKit.MUTED, Typeface.NORMAL);
        LinearLayout.LayoutParams metaParams = UiKit.lp(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        metaParams.topMargin = UiKit.dp(activity, 3);
        metaView.setLayoutParams(metaParams);
        body.addView(metaView);

        row.addView(dot);
        row.addView(body);
        return row;
    }

    private String newsUpdatedText(JSONObject news) {
        if (news == null) return "Loading latest headlines…";
        String warning = news.isNull("warning") ? "" : news.optString("warning", "");
        boolean saved = "stale-fallback".equals(news.optString("cacheStatus", "")) || !warning.isEmpty();
        String when = UiKit.fmtDateTime(news.optString("fetchedAt", ""));
        return saved ? "Saved headlines from " + when : "Updated " + when;
    }

    private String newsSourcesText(JSONObject news) {
        if (news == null) return "";
        JSONArray sources = news.optJSONArray("sources");
        if (sources == null || sources.length() == 0) return "";
        StringBuilder builder = new StringBuilder("Sources: ");
        for (int i = 0; i < sources.length(); i++) {
            if (i > 0) builder.append(" · ");
            builder.append(sources.optString(i, ""));
        }
        return builder.toString();
    }

    private String newsWarning(JSONObject news) {
        if (news == null) return "";
        String warning = news.isNull("warning") ? "" : news.optString("warning", "");
        if (!warning.isEmpty()) return warning + " These are the last saved headlines.";
        if ("stale-fallback".equals(news.optString("cacheStatus", ""))) {
            return "Fresh news could not be fetched right now. These are the last saved headlines.";
        }
        return "";
    }

    // ---------------------------------------------------------------------
    // About / how this works
    // ---------------------------------------------------------------------

    private void buildAbout() {
        LinearLayout intro = UiKit.card(activity);
        LinearLayout.LayoutParams introParams = UiKit.lp(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        introParams.topMargin = UiKit.dp(activity, 18);
        intro.setLayoutParams(introParams);
        TextView eyebrow = UiKit.medium(activity, "HOW THIS WORKS", 10, UiKit.ACCENT);
        eyebrow.setLetterSpacing(0.12f);
        intro.addView(eyebrow);
        TextView title = UiKit.bold(activity, "Five simple tests. One score out of 100.", 20, UiKit.INK);
        title.setLineSpacing(0f, 1.05f);
        LinearLayout.LayoutParams titleParams = UiKit.lp(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        titleParams.topMargin = UiKit.dp(activity, 8);
        title.setLayoutParams(titleParams);
        intro.addView(title);
        TextView p = UiKit.tv(activity,
                "Each test gives up to 20 points. The higher the total, the more the signals line up in the stock's favour today. "
                        + "PratiStock checks 200 NSE stocks: 100 large, 50 midcap and 50 smallcap.",
                12.5f, UiKit.MUTED, Typeface.NORMAL);
        p.setLineSpacing(0f, 1.2f);
        LinearLayout.LayoutParams pParams = UiKit.lp(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        pParams.topMargin = UiKit.dp(activity, 8);
        p.setLayoutParams(pParams);
        intro.addView(p);
        content.addView(intro);

        // Institutional lens note.
        LinearLayout lens = UiKit.card(activity);
        LinearLayout.LayoutParams lensParams = UiKit.lp(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        lensParams.topMargin = UiKit.dp(activity, 12);
        lens.setLayoutParams(lensParams);
        lens.addView(UiKit.bold(activity, "Institutional lens", 16, UiKit.INK));
        TextView lensText = UiKit.tv(activity,
                "For each stock, PratiStock shows the latest reported institutional holding, promoter holding, the 50-day and 200-day price averages, the analyst target and basic valuation. "
                        + "The 'Institutional radar' and 'PratiStock take' are plain rules built on these numbers. They are not actual fund flow data, and they do not know what any fund is buying today.",
                12, UiKit.MUTED, Typeface.NORMAL);
        lensText.setLineSpacing(0f, 1.18f);
        LinearLayout.LayoutParams lensTextParams = UiKit.lp(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        lensTextParams.topMargin = UiKit.dp(activity, 8);
        lensText.setLayoutParams(lensTextParams);
        lens.addView(lensText);
        content.addView(lens);

        // The five checks.
        LinearLayout methods = UiKit.card(activity);
        LinearLayout.LayoutParams methodsParams = UiKit.lp(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        methodsParams.topMargin = UiKit.dp(activity, 12);
        methods.setLayoutParams(methodsParams);
        methods.addView(UiKit.bold(activity, "The five checks", 16, UiKit.INK));

        String[] methodTitles = {
                "Price trend", "6-month momentum", "Profit growth", "Debt check", "Analyst & news view"
        };
        String[] methodTexts = {
                "Is the price above its 50-day and 200-day average? These are the average closing prices over the last 50 and 200 trading days. A price above both usually means buyers are in control.",
                "Did the stock go up over the last six months? Did it do better than the Nifty 50? We want both. Beating the index is a sign the stock has real strength behind it.",
                "Did profit in the latest quarter go up from the same quarter a year ago? Growing profit is a good sign. A fall in profit costs points. If quarterly numbers are missing, we use the latest full year instead.",
                "How much does the company borrow compared with its net worth? Lower is safer. Banks, lenders and insurers get a neutral score here, because borrowing is a normal part of their business.",
                "What do analysts who follow the company say? We use their average rating and target price for up to 14 points. Then we check recent headlines for up to 6 points. The news check is a simple keyword count on headlines, not a full reading of each article."
        };
        for (int i = 0; i < methodTitles.length; i++) {
            if (i > 0) {
                View divider = UiKit.divider(activity);
                LinearLayout.LayoutParams divParams = UiKit.lp(
                        ViewGroup.LayoutParams.MATCH_PARENT, Math.max(1, UiKit.dp(activity, 1)));
                divParams.topMargin = UiKit.dp(activity, 12);
                divParams.bottomMargin = UiKit.dp(activity, 12);
                divider.setLayoutParams(divParams);
                methods.addView(divider);
            }
            LinearLayout top = UiKit.horizontal(activity);
            LinearLayout.LayoutParams topParams = UiKit.lp(
                    ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            topParams.topMargin = i == 0 ? UiKit.dp(activity, 12) : 0;
            top.setLayoutParams(topParams);
            TextView num = UiKit.bold(activity, String.valueOf(i + 1), 13, UiKit.BRAND);
            num.setGravity(Gravity.CENTER);
            num.setBackground(UiKit.circleBg(UiKit.SOFT_BG, activity));
            num.setLayoutParams(UiKit.lp(UiKit.dp(activity, 28), UiKit.dp(activity, 28)));
            top.addView(num);
            TextView name = UiKit.medium(activity, methodTitles[i], 14, UiKit.INK);
            LinearLayout.LayoutParams nameParams = UiKit.lpWeight(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
            nameParams.leftMargin = UiKit.dp(activity, 9);
            name.setLayoutParams(nameParams);
            top.addView(name);
            top.addView(UiKit.pill(activity, "20 pts", UiKit.BRAND, UiKit.SOFT_BG, 10));
            methods.addView(top);

            TextView desc = UiKit.tv(activity, methodTexts[i], 12, UiKit.MUTED, Typeface.NORMAL);
            desc.setLineSpacing(0f, 1.18f);
            LinearLayout.LayoutParams descParams = UiKit.lp(
                    ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            descParams.topMargin = UiKit.dp(activity, 7);
            desc.setLayoutParams(descParams);
            methods.addView(desc);
        }
        content.addView(methods);

        // Score guide.
        LinearLayout guide = UiKit.card(activity);
        LinearLayout.LayoutParams guideParams = UiKit.lp(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        guideParams.topMargin = UiKit.dp(activity, 12);
        guide.setLayoutParams(guideParams);
        guide.addView(UiKit.bold(activity, "Score guide", 16, UiKit.INK));
        guide.addView(guideRow("70–100", "Looks strong", UiKit.GOOD));
        guide.addView(guideRow("45–69", "Watch it", UiKit.WARN));
        guide.addView(guideRow("0–44", "Avoid", UiKit.BAD));
        TextView guideNote = UiKit.tv(activity,
                "A high score means the five signals look good today. It does not mean the stock is cheap, or that its price cannot fall. Scores compare stocks with each other.",
                11.5f, UiKit.MUTED, Typeface.NORMAL);
        guideNote.setLineSpacing(0f, 1.18f);
        LinearLayout.LayoutParams noteParams = UiKit.lp(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        noteParams.topMargin = UiKit.dp(activity, 10);
        guideNote.setLayoutParams(noteParams);
        guide.addView(guideNote);
        content.addView(guide);

        // Features.
        LinearLayout features = UiKit.card(activity);
        LinearLayout.LayoutParams featuresParams = UiKit.lp(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        featuresParams.topMargin = UiKit.dp(activity, 12);
        features.setLayoutParams(featuresParams);
        features.addView(UiKit.bold(activity, "Paper trading and My Stocks", 16, UiKit.INK));
        TextView featureText = UiKit.tv(activity,
                "Paper trading starts with ₹10,00,000 of virtual cash. It fills orders at the last loaded price. It is only for practice. "
                        + "My Stocks stores the shares you really own on this phone. It compares your average price with the live price, trend, analyst target and institutional data, then shows a rule-based take with an add zone and a review level. Your data stays on this phone. There is no login and no broker link.",
                12, UiKit.MUTED, Typeface.NORMAL);
        featureText.setLineSpacing(0f, 1.18f);
        LinearLayout.LayoutParams featureParams = UiKit.lp(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        featureParams.topMargin = UiKit.dp(activity, 8);
        featureText.setLayoutParams(featureParams);
        features.addView(featureText);
        content.addView(features);

        // Sources.
        LinearLayout sources = UiKit.card(activity);
        LinearLayout.LayoutParams srcParams = UiKit.lp(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        srcParams.topMargin = UiKit.dp(activity, 12);
        sources.setLayoutParams(srcParams);
        sources.addView(UiKit.bold(activity, "Where the numbers come from", 16, UiKit.INK));
        TextView srcText = UiKit.tv(activity,
                "Prices, quarterly or annual results, analyst ratings, institutional holding and basic valuation come from Yahoo Finance public data. Company news comes from Google News RSS. Market headlines come from Economic Times, Mint and Google News RSS. Scores are cached for 10 minutes. Fast news updates every 60 seconds, and Refresh checks everything again. Free data can be delayed or wrong.",
                12, UiKit.MUTED, Typeface.NORMAL);
        srcText.setLineSpacing(0f, 1.18f);
        LinearLayout.LayoutParams srcTextParams = UiKit.lp(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        srcTextParams.topMargin = UiKit.dp(activity, 8);
        srcText.setLayoutParams(srcTextParams);
        sources.addView(srcText);
        content.addView(sources);

        // Disclaimer.
        LinearLayout disclaimer = UiKit.vertical(activity);
        disclaimer.setBackground(UiKit.strokeBg(UiKit.SOFT_WARN, 0x55FBBF24, activity, 20, 1));
        int dPad = UiKit.dp(activity, 16);
        disclaimer.setPadding(dPad, dPad, dPad, dPad);
        LinearLayout.LayoutParams disParams = UiKit.lp(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        disParams.topMargin = UiKit.dp(activity, 12);
        disclaimer.setLayoutParams(disParams);
        disclaimer.addView(UiKit.bold(activity, "This is an information tool, not financial advice.", 14, 0xFFFDE68A));
        TextView disText = UiKit.tv(activity,
                "PratiStock only ranks stocks from public data. Analyst views are the average of analysts who cover the company, and they can be wrong. News tone is a simple keyword check on headlines. Institutional holding is the latest reported number, not today's buying or selling. "
                        + "The app does not know your goals, taxes or risk. It does not connect to a broker and cannot place real orders. Paper trades are virtual. Check prices on NSE or BSE, and talk to a registered financial adviser before you invest.",
                12, 0xFFF5D58C, Typeface.NORMAL);
        disText.setLineSpacing(0f, 1.18f);
        LinearLayout.LayoutParams disTextParams = UiKit.lp(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        disTextParams.topMargin = UiKit.dp(activity, 7);
        disText.setLayoutParams(disTextParams);
        disclaimer.addView(disText);
        content.addView(disclaimer);

        TextView footer = UiKit.tv(activity, "PratiStock 4.0 · Built for Pratik · Information only",
                11, UiKit.MUTED, Typeface.NORMAL);
        footer.setGravity(Gravity.CENTER);
        LinearLayout.LayoutParams footerParams = UiKit.lp(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        footerParams.topMargin = UiKit.dp(activity, 16);
        footer.setLayoutParams(footerParams);
        content.addView(footer);
    }

    private LinearLayout guideRow(String range, String label, int color) {
        LinearLayout row = UiKit.horizontal(activity);
        LinearLayout.LayoutParams params = UiKit.lp(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        params.topMargin = UiKit.dp(activity, 10);
        row.setLayoutParams(params);
        View dot = new View(activity);
        dot.setBackground(UiKit.circleBg(color, activity));
        LinearLayout.LayoutParams dotParams = UiKit.lp(UiKit.dp(activity, 10), UiKit.dp(activity, 10));
        dotParams.rightMargin = UiKit.dp(activity, 9);
        dot.setLayoutParams(dotParams);
        row.addView(dot);
        TextView rangeView = UiKit.bold(activity, range, 13, UiKit.INK);
        row.addView(rangeView);
        row.addView(UiKit.medium(activity, "  " + label, 13, color));
        return row;
    }
}

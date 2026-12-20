package in.stocksathi.app;

import android.app.Activity;
import android.graphics.Color;
import android.graphics.Typeface;
import android.os.Bundle;
import android.text.TextUtils;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.ImageButton;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

import org.json.JSONArray;
import org.json.JSONObject;

import java.util.Locale;

public class StockDetailActivity extends Activity {
    private JSONObject stock;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        getWindow().setStatusBarColor(UiKit.BG);

        JSONObject parsed;
        try {
            parsed = new JSONObject(getIntent().getStringExtra("stock"));
        } catch (Exception ignored) {
            parsed = new JSONObject();
        }
        stock = parsed;

        LinearLayout root = UiKit.vertical(this);
        root.setBackgroundColor(UiKit.BG);

        root.addView(buildAppBar(), UiKit.lp(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));

        ScrollView scroll = new ScrollView(this);
        scroll.setBackgroundColor(UiKit.BG);
        scroll.setFillViewport(true);
        LinearLayout content = UiKit.vertical(this);
        content.setPadding(UiKit.dp(this, 14), UiKit.dp(this, 12), UiKit.dp(this, 14), UiKit.dp(this, 28));
        scroll.addView(content, new ScrollView.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        root.addView(scroll, UiKit.lpWeight(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f));

        setContentView(root);
        renderContent(content);
    }

    private LinearLayout buildAppBar() {
        LinearLayout wrapper = UiKit.vertical(this);
        wrapper.setBackgroundColor(UiKit.BG);
        LinearLayout bar = UiKit.horizontal(this);
        bar.setBackgroundColor(UiKit.BG);
        bar.setMinimumHeight(UiKit.dp(this, 62));
        bar.setPadding(UiKit.dp(this, 6), UiKit.dp(this, 9), UiKit.dp(this, 16), UiKit.dp(this, 9));

        ImageButton back = new ImageButton(this);
        back.setImageResource(R.drawable.ic_back);
        back.setColorFilter(UiKit.INK);
        back.setScaleType(ImageView.ScaleType.FIT_CENTER);
        back.setPadding(UiKit.dp(this, 10), UiKit.dp(this, 10), UiKit.dp(this, 10), UiKit.dp(this, 10));
        UiKit.pressable(back, UiKit.circleBg(Color.TRANSPARENT, this), 0x33FFFFFF);
        back.setLayoutParams(UiKit.lp(UiKit.dp(this, 44), UiKit.dp(this, 44)));
        back.setContentDescription("Back");
        back.setOnClickListener(v -> finish());
        bar.addView(back);

        LinearLayout titles = UiKit.vertical(this);
        LinearLayout.LayoutParams titleParams = UiKit.lpWeight(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
        titleParams.leftMargin = UiKit.dp(this, 6);
        titles.setLayoutParams(titleParams);
        titles.addView(UiKit.bold(this, "Institutional view", 18, UiKit.INK));
        TextView sub = UiKit.tv(this, stock.optString("name", "Stock"), 11.5f, UiKit.MUTED, Typeface.NORMAL);
        sub.setSingleLine(true);
        sub.setEllipsize(TextUtils.TruncateAt.END);
        LinearLayout.LayoutParams subParams = UiKit.lp(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        subParams.topMargin = UiKit.dp(this, 2);
        sub.setLayoutParams(subParams);
        titles.addView(sub);
        bar.addView(titles);
        wrapper.addView(bar);
        wrapper.addView(UiKit.divider(this));
        return wrapper;
    }

    private void renderContent(LinearLayout content) {
        content.addView(buildHero());

        JSONObject holding = PortfolioStore.getHoldings(this).optJSONObject(stock.optString("symbol", ""));
        if (holding != null) {
            LinearLayout mine = buildPositionCard(holding);
            LinearLayout.LayoutParams params = UiKit.lp(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            params.topMargin = UiKit.dp(this, 12);
            mine.setLayoutParams(params);
            content.addView(mine);
        }

        content.addView(buildInstitutionalCard());
        content.addView(buildChecksCard());
        content.addView(buildAnalystCard());
        content.addView(buildNewsCard());

        TextView disclaimer = UiKit.tv(this,
                "PratiStock gives information only. It is not financial advice. Institutional holding is the latest reported number, not today's fund flows. Free data can be delayed or wrong. Check prices on NSE or BSE before you act.",
                11, UiKit.MUTED, Typeface.NORMAL);
        disclaimer.setGravity(Gravity.CENTER);
        disclaimer.setLineSpacing(0f, 1.2f);
        LinearLayout.LayoutParams disParams = UiKit.lp(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        disParams.topMargin = UiKit.dp(this, 4);
        disclaimer.setLayoutParams(disParams);
        content.addView(disclaimer);
    }

    private LinearLayout buildHero() {
        String verdict = stock.optString("verdict", "watch");
        int score = stock.optInt("score", 0);

        LinearLayout card = UiKit.vertical(this);
        card.setBackground(UiKit.gradientBg(new int[]{0xFF1E1B4B, 0xFF4338CA, 0xFF7C3AED}, this, 26));
        card.setElevation(UiKit.dp(this, 4));
        int pad = UiKit.dp(this, 18);
        card.setPadding(pad, pad, pad, pad);

        LinearLayout top = UiKit.horizontal(this);
        top.setGravity(Gravity.TOP);

        LinearLayout idBlock = UiKit.vertical(this);
        idBlock.setLayoutParams(UiKit.lpWeight(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        TextView name = UiKit.bold(this, stock.optString("name", "Stock"), 21, Color.WHITE);
        name.setLineSpacing(0f, 1.05f);
        idBlock.addView(name);
        TextView ticker = UiKit.medium(this, stock.optString("ticker", "") + " · NSE · "
                + UiKit.capLabel(stock.optString("cap", "large")), 12, 0xFFC7D2FE);
        LinearLayout.LayoutParams tickerParams = UiKit.lp(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        tickerParams.topMargin = UiKit.dp(this, 5);
        ticker.setLayoutParams(tickerParams);
        idBlock.addView(ticker);
        TextView sector = UiKit.tv(this, stock.optString("sector", ""), 12, 0xFFA5B4FC, Typeface.NORMAL);
        LinearLayout.LayoutParams sectorParams = UiKit.lp(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        sectorParams.topMargin = UiKit.dp(this, 3);
        sector.setLayoutParams(sectorParams);
        idBlock.addView(sector);

        LinearLayout.LayoutParams ringParams = UiKit.lp(UiKit.dp(this, 66), UiKit.dp(this, 66));
        ringParams.leftMargin = UiKit.dp(this, 10);
        ScoreRingView ring = new ScoreRingView(this);
        ring.setLayoutParams(ringParams);
        ring.setScore(score, verdict);

        top.addView(idBlock);
        top.addView(ring);
        card.addView(top);

        LinearLayout quoteRow = UiKit.horizontal(this);
        LinearLayout.LayoutParams quoteParams = UiKit.lp(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        quoteParams.topMargin = UiKit.dp(this, 15);
        quoteRow.setLayoutParams(quoteParams);

        TextView verdictPill = UiKit.pill(this, "● " + stock.optString("verdictLabel", "Watch it"),
                Color.WHITE, 0x33FFFFFF, 11.5f);
        quoteRow.addView(verdictPill);

        View filler = new View(this);
        filler.setLayoutParams(UiKit.lpWeight(0, 1, 1f));
        quoteRow.addView(filler);

        LinearLayout priceBlock = UiKit.vertical(this);
        priceBlock.setGravity(Gravity.END);
        priceBlock.setLayoutParams(UiKit.lp(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        TextView price = UiKit.display(this, UiKit.fmtPrice(Research.optDouble(stock, "price")), 22, Color.WHITE);
        price.setGravity(Gravity.END);
        priceBlock.addView(price);
        TextView change = buildChangeView();
        LinearLayout.LayoutParams changeParams = UiKit.lp(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        changeParams.topMargin = UiKit.dp(this, 2);
        change.setLayoutParams(changeParams);
        priceBlock.addView(change);
        quoteRow.addView(priceBlock);
        card.addView(quoteRow);

        return card;
    }

    private LinearLayout buildPositionCard(JSONObject holding) {
        double qty = holding.optDouble("qty", 0);
        double avg = holding.optDouble("avgPrice", 0);
        JSONObject advice = Research.holdingAdvice(stock, qty, avg);
        String tone = advice.optString("tone", "neutral");
        int toneColor = "good".equals(tone) ? UiKit.GOOD : "bad".equals(tone) ? UiKit.BAD
                : "warn".equals(tone) ? UiKit.WARN : UiKit.CYAN;
        int toneSoft = "good".equals(tone) ? UiKit.SOFT_GOOD : "bad".equals(tone) ? UiKit.SOFT_BAD
                : "warn".equals(tone) ? UiKit.SOFT_WARN : UiKit.SOFT_NEUTRAL;

        LinearLayout card = UiKit.card(this);
        LinearLayout head = UiKit.horizontal(this);
        TextView label = UiKit.medium(this, "YOUR POSITION · PRATISTOCK TAKE", 9.5f, toneColor);
        label.setLetterSpacing(0.1f);
        label.setLayoutParams(UiKit.lpWeight(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        head.addView(label);
        head.addView(UiKit.pill(this, advice.optString("action", "HOLD"), toneColor, toneSoft, 10));
        card.addView(head);

        TextView qtyLine = UiKit.tv(this,
                UiKit.fmtQty(qty) + " shares @ avg " + UiKit.fmtPrice(avg) + " · P&L "
                        + UiKit.fmtSignedMoney(advice.optDouble("pnl", 0))
                        + " (" + UiKit.fmtSignedPct(advice.optDouble("pnlPct", 0)) + ")",
                12, UiKit.MUTED, Typeface.NORMAL);
        LinearLayout.LayoutParams qtyParams = UiKit.lp(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        qtyParams.topMargin = UiKit.dp(this, 8);
        qtyLine.setLayoutParams(qtyParams);
        card.addView(qtyLine);

        TextView headline = UiKit.bold(this, advice.optString("headline", ""), 16, UiKit.INK);
        LinearLayout.LayoutParams hParams = UiKit.lp(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        hParams.topMargin = UiKit.dp(this, 8);
        headline.setLayoutParams(hParams);
        card.addView(headline);

        TextView detail = UiKit.tv(this, advice.optString("detail", ""), 12.5f, UiKit.MUTED, Typeface.NORMAL);
        detail.setLineSpacing(0f, 1.18f);
        LinearLayout.LayoutParams dParams = UiKit.lp(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        dParams.topMargin = UiKit.dp(this, 6);
        detail.setLayoutParams(dParams);
        card.addView(detail);

        card.addView(adviceLine(advice.optString("addLine", ""), toneColor));
        card.addView(adviceLine(advice.optString("riskLine", ""), UiKit.MUTED));
        card.addView(adviceLine(advice.optString("targetLine", ""), UiKit.MUTED));
        return card;
    }

    private TextView adviceLine(String text, int color) {
        TextView line = UiKit.tv(this, "• " + text, 12, color, Typeface.NORMAL);
        line.setLineSpacing(0f, 1.16f);
        LinearLayout.LayoutParams params = UiKit.lp(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        params.topMargin = UiKit.dp(this, 7);
        line.setLayoutParams(params);
        return line;
    }

    private LinearLayout buildInstitutionalCard() {
        JSONObject lens = Research.institutionalLens(stock);
        String tone = lens.optString("tone", "neutral");
        int toneColor = "good".equals(tone) ? UiKit.GOOD : "bad".equals(tone) ? UiKit.BAD : UiKit.CYAN;

        LinearLayout card = UiKit.card(this);
        LinearLayout.LayoutParams cardParams = UiKit.lp(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        cardParams.topMargin = UiKit.dp(this, 12);
        card.setLayoutParams(cardParams);

        TextView eyebrow = UiKit.medium(this, "INSTITUTIONAL LENS", 10, UiKit.ACCENT);
        eyebrow.setLetterSpacing(0.13f);
        card.addView(eyebrow);

        LinearLayout titleRow = UiKit.horizontal(this);
        LinearLayout.LayoutParams titleRowParams = UiKit.lp(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        titleRowParams.topMargin = UiKit.dp(this, 7);
        titleRow.setLayoutParams(titleRowParams);
        TextView title = UiKit.bold(this, lens.optString("title", "Institutional view"), 17, UiKit.INK);
        title.setLayoutParams(UiKit.lpWeight(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        titleRow.addView(title);
        View dot = new View(this);
        dot.setBackground(UiKit.circleBg(toneColor, this));
        dot.setLayoutParams(UiKit.lp(UiKit.dp(this, 10), UiKit.dp(this, 10)));
        titleRow.addView(dot);
        card.addView(titleRow);

        TextView summary = UiKit.tv(this, lens.optString("summary", ""), 12.5f, UiKit.MUTED, Typeface.NORMAL);
        summary.setLineSpacing(0f, 1.2f);
        LinearLayout.LayoutParams sumParams = UiKit.lp(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        sumParams.topMargin = UiKit.dp(this, 7);
        summary.setLayoutParams(sumParams);
        card.addView(summary);

        JSONArray rows = lens.optJSONArray("rows");
        if (rows != null) {
            for (int i = 0; i < rows.length(); i++) {
                JSONObject row = rows.optJSONObject(i);
                if (row == null) continue;
                String status = row.optString("status", "neutral");
                LinearLayout item = UiKit.vertical(this);
                LinearLayout.LayoutParams itemParams = UiKit.lp(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
                itemParams.topMargin = UiKit.dp(this, 12);
                item.setLayoutParams(itemParams);

                LinearLayout top = UiKit.horizontal(this);
                TextView statusDot = UiKit.bold(this, UiKit.statusSymbol(status), 10, UiKit.statusColor(status));
                statusDot.setGravity(Gravity.CENTER);
                statusDot.setBackground(UiKit.circleBg(UiKit.statusSoft(status), this));
                LinearLayout.LayoutParams dotParams = UiKit.lp(UiKit.dp(this, 22), UiKit.dp(this, 22));
                dotParams.rightMargin = UiKit.dp(this, 9);
                statusDot.setLayoutParams(dotParams);
                top.addView(statusDot);

                TextView label = UiKit.medium(this, row.optString("label", ""), 13, UiKit.INK);
                label.setLayoutParams(UiKit.lpWeight(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
                top.addView(label);

                TextView value = UiKit.medium(this, row.optString("value", ""), 12.5f, UiKit.statusColor(status));
                value.setGravity(Gravity.END);
                top.addView(value);
                item.addView(top);

                TextView note = UiKit.tv(this, row.optString("note", ""), 11.5f, UiKit.MUTED, Typeface.NORMAL);
                note.setLineSpacing(0f, 1.15f);
                LinearLayout.LayoutParams noteParams = UiKit.lp(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
                noteParams.topMargin = UiKit.dp(this, 4);
                noteParams.leftMargin = UiKit.dp(this, 31);
                note.setLayoutParams(noteParams);
                item.addView(note);
                card.addView(item);
            }
        }

        TextView footNote = UiKit.tv(this,
                "How to read this: large institutions tend to stay with companies that have a rising long trend, steady profit and a strong analyst view. They often add on dips to the 50-day average. This is a rule-based view from public data, not a record of live fund flows.",
                11, UiKit.MUTED, Typeface.NORMAL);
        footNote.setLineSpacing(0f, 1.18f);
        LinearLayout.LayoutParams footParams = UiKit.lp(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        footParams.topMargin = UiKit.dp(this, 14);
        footNote.setLayoutParams(footParams);
        card.addView(footNote);
        return card;
    }

    private LinearLayout buildChecksCard() {
        LinearLayout checks = UiKit.card(this);
        LinearLayout.LayoutParams checksParams = UiKit.lp(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        checksParams.topMargin = UiKit.dp(this, 12);
        checks.setLayoutParams(checksParams);
        LinearLayout checksHead = UiKit.horizontal(this);
        TextView checksTitle = UiKit.bold(this, "Five checks", 16, UiKit.INK);
        checksTitle.setLayoutParams(UiKit.lpWeight(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        checksHead.addView(checksTitle);
        checksHead.addView(UiKit.pill(this, stock.optInt("score", 0) + " / 100", UiKit.ACCENT, UiKit.SOFT_GOOD, 11));
        checks.addView(checksHead);
        checks.addView(UiKit.spacer(this, 2));
        UiKit.addSignals(this, checks, stock.optJSONArray("signals"));
        return checks;
    }

    private LinearLayout buildAnalystCard() {
        LinearLayout analystCard = UiKit.card(this);
        LinearLayout.LayoutParams analystParams = UiKit.lp(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        analystParams.topMargin = UiKit.dp(this, 12);
        analystCard.setLayoutParams(analystParams);
        analystCard.addView(UiKit.bold(this, "Analyst view", 16, UiKit.INK));
        JSONObject analyst = stock.optJSONObject("analyst");
        String ratingLabel = analyst == null || analyst.isNull("ratingLabel") ? "" : analyst.optString("ratingLabel", "");
        int analysts = analyst == null ? 0 : analyst.optInt("analysts", 0);
        if (!ratingLabel.isEmpty() && analysts > 0) {
            analystCard.addView(infoRow("Average rating", ratingLabel, UiKit.INK));
            analystCard.addView(infoRow("Analysts covering", String.valueOf(analysts), UiKit.INK));
            double target = Research.optDouble(analyst, "targetMean");
            if (Double.isFinite(target)) {
                analystCard.addView(infoRow("Average target price", UiKit.fmtTarget(target), UiKit.INK));
            }
            double upside = Research.optDouble(analyst, "upsidePct");
            if (Double.isFinite(upside)) {
                analystCard.addView(infoRow("Vs today's price", UiKit.fmtSignedPct(upside),
                        upside >= 0 ? UiKit.GOOD : UiKit.BAD));
            }
            TextView note = UiKit.tv(this,
                    "Analyst views are the average of analysts who follow this company. They can be wrong.",
                    11, UiKit.MUTED, Typeface.NORMAL);
            LinearLayout.LayoutParams noteParams = UiKit.lp(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            noteParams.topMargin = UiKit.dp(this, 10);
            note.setLayoutParams(noteParams);
            analystCard.addView(note);
        } else {
            TextView empty = UiKit.tv(this,
                    "No analyst rating is available for this stock right now. The analyst part of the score is neutral.",
                    12, UiKit.MUTED, Typeface.NORMAL);
            LinearLayout.LayoutParams emptyParams = UiKit.lp(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            emptyParams.topMargin = UiKit.dp(this, 8);
            empty.setLayoutParams(emptyParams);
            analystCard.addView(empty);
        }
        return analystCard;
    }

    private LinearLayout buildNewsCard() {
        LinearLayout newsCard = UiKit.card(this);
        LinearLayout.LayoutParams newsParams = UiKit.lp(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        newsParams.topMargin = UiKit.dp(this, 12);
        newsCard.setLayoutParams(newsParams);

        JSONObject news = stock.optJSONObject("news");
        String tone = news == null ? "none" : news.optString("tone", "neutral");
        String toneLabel = news == null || news.isNull("toneLabel") ? "No fresh news" : news.optString("toneLabel", "No fresh news");
        LinearLayout newsHead = UiKit.horizontal(this);
        TextView newsTitle = UiKit.bold(this, "In the news", 16, UiKit.INK);
        newsTitle.setLayoutParams(UiKit.lpWeight(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        newsHead.addView(newsTitle);
        newsHead.addView(UiKit.pill(this, toneLabel, UiKit.toneColor(tone), UiKit.toneSoft(tone), 10.5f));
        newsCard.addView(newsHead);

        JSONArray headlines = news == null ? null : news.optJSONArray("headlines");
        if (headlines == null || headlines.length() == 0) {
            TextView empty = UiKit.tv(this, "No fresh company headlines were found in the last 14 days.",
                    12, UiKit.MUTED, Typeface.NORMAL);
            LinearLayout.LayoutParams emptyParams = UiKit.lp(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            emptyParams.topMargin = UiKit.dp(this, 10);
            empty.setLayoutParams(emptyParams);
            newsCard.addView(empty);
        } else {
            int shown = Math.min(4, headlines.length());
            for (int i = 0; i < shown; i++) {
                JSONObject item = headlines.optJSONObject(i);
                if (item == null) continue;
                if (i > 0) {
                    View divider = UiKit.divider(this);
                    LinearLayout.LayoutParams divParams = UiKit.lp(ViewGroup.LayoutParams.MATCH_PARENT, Math.max(1, UiKit.dp(this, 1)));
                    divParams.topMargin = UiKit.dp(this, 11);
                    divParams.bottomMargin = UiKit.dp(this, 11);
                    divider.setLayoutParams(divParams);
                    newsCard.addView(divider);
                }
                TextView title = UiKit.medium(this, item.optString("title", "Headline"), 13, UiKit.INK);
                final String link = item.optString("link", "");
                if (link.startsWith("http://") || link.startsWith("https://")) {
                    title.setOnClickListener(v -> UiKit.openUrl(this, link));
                }
                LinearLayout.LayoutParams titleParams = UiKit.lp(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
                titleParams.topMargin = i == 0 ? UiKit.dp(this, 11) : 0;
                title.setLayoutParams(titleParams);
                newsCard.addView(title);

                String metaText = item.optString("source", "News");
                String relative = UiKit.fmtRelative(item.optString("publishedAt", ""));
                if (!relative.isEmpty()) metaText += " · " + relative;
                TextView meta = UiKit.tv(this, metaText, 11, UiKit.MUTED, Typeface.NORMAL);
                LinearLayout.LayoutParams metaParams = UiKit.lp(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
                metaParams.topMargin = UiKit.dp(this, 3);
                meta.setLayoutParams(metaParams);
                newsCard.addView(meta);
            }
        }
        return newsCard;
    }

    private TextView buildChangeView() {
        double pct = Research.optDouble(stock, "changePercent");
        double change = Research.optDouble(stock, "change");
        if (!Double.isFinite(pct)) pct = 0;
        if (!Double.isFinite(change)) change = 0;
        String arrow = pct > 0.0001 ? "▲" : pct < -0.0001 ? "▼" : "•";
        int color = pct > 0.0001 ? 0xFF86EFAC : pct < -0.0001 ? 0xFFFDA4AF : 0xFFC7D2FE;
        String pctText = (pct > 0 ? "+" : "") + String.format(Locale.US, "%.2f%%", pct);
        String text = arrow + " " + UiKit.fmtChange(change) + " (" + pctText + ") today";
        TextView view = UiKit.medium(this, text, 11.5f, color);
        view.setGravity(Gravity.END);
        return view;
    }

    private LinearLayout infoRow(String label, String value, int valueColor) {
        LinearLayout row = UiKit.horizontal(this);
        LinearLayout.LayoutParams params = UiKit.lp(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        params.topMargin = UiKit.dp(this, 10);
        row.setLayoutParams(params);
        TextView left = UiKit.tv(this, label, 12.5f, UiKit.MUTED, Typeface.NORMAL);
        left.setLayoutParams(UiKit.lpWeight(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        TextView right = UiKit.medium(this, value, 13, valueColor);
        right.setGravity(Gravity.END);
        row.addView(left);
        row.addView(right);
        return row;
    }
}

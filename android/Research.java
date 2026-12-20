package in.stocksathi.app;

import org.json.JSONArray;
import org.json.JSONObject;

import java.util.Locale;

// Rule-based research helper. It reads the same public data as the score card and
// turns it into an institutional-style view and a simple review for a real holding.
// It is information only, not financial advice.
final class Research {
    private Research() {}

    static JSONObject findStock(JSONArray stocks, String symbol) {
        if (stocks == null || symbol == null) return null;
        for (int i = 0; i < stocks.length(); i++) {
            JSONObject stock = stocks.optJSONObject(i);
            if (stock != null && symbol.equals(stock.optString("symbol", ""))) return stock;
        }
        return null;
    }

    static JSONObject optObject(JSONObject parent, String key) {
        if (parent == null) return null;
        JSONObject child = parent.optJSONObject(key);
        return child == null || child.isNull(key) ? child : child;
    }

    static double optDouble(JSONObject obj, String key) {
        if (obj == null || !obj.has(key) || obj.isNull(key)) return Double.NaN;
        double value = obj.optDouble(key, Double.NaN);
        return Double.isFinite(value) ? value : Double.NaN;
    }

    private static JSONObject row(String label, String value, String note, String status) {
        JSONObject row = new JSONObject();
        try {
            row.put("label", label);
            row.put("value", value);
            row.put("note", note);
            row.put("status", status);
        } catch (Exception ignored) {
            // Fields are plain strings and numbers.
        }
        return row;
    }

    // Institutional lens: ownership, trend, analyst view and valuation in plain words.
    static JSONObject institutionalLens(JSONObject stock) {
        JSONObject holdings = stock.optJSONObject("holdings");
        JSONObject metrics = stock.optJSONObject("metrics");
        JSONObject analyst = stock.optJSONObject("analyst");
        JSONObject valuation = stock.optJSONObject("valuation");
        int score = stock.optInt("score", 0);
        String verdict = stock.optString("verdict", "watch");

        double instPct = optDouble(holdings, "institutionsPct");
        double insiderPct = optDouble(holdings, "insidersPct");
        double vs50 = optDouble(metrics, "priceVs50Pct");
        double vs200 = optDouble(metrics, "priceVs200Pct");
        double upside = optDouble(analyst, "upsidePct");
        double target = optDouble(analyst, "targetMean");
        double pe = optDouble(valuation, "trailingPE");
        double pb = optDouble(valuation, "priceToBook");

        JSONArray rows = new JSONArray();

        if (Double.isFinite(instPct)) {
            String status = instPct >= 25 ? "good" : instPct >= 10 ? "neutral" : "warn";
            String note = instPct >= 25
                    ? "Strong institutional ownership. Large funds hold a big stake."
                    : instPct >= 10 ? "Moderate institutional ownership."
                    : "Low institutional ownership. Big funds hold little here.";
            rows.put(row("Institutional holding", String.format(Locale.US, "%.1f%%", instPct), note, status));
        } else {
            rows.put(row("Institutional holding", "N/A", "Latest ownership data is not available right now.", "neutral"));
        }

        if (Double.isFinite(insiderPct)) {
            String status = insiderPct >= 50 ? "good" : insiderPct >= 30 ? "neutral" : "warn";
            String note = insiderPct >= 50
                    ? "Promoters hold a majority. Their interests are tied to the company."
                    : insiderPct >= 30 ? "Promoters hold a meaningful stake."
                    : "Promoter holding is small. Watch for pledging or selling.";
            rows.put(row("Promoter / insider holding", String.format(Locale.US, "%.1f%%", insiderPct), note, status));
        }

        if (Double.isFinite(vs50)) {
            String status = vs50 > 0 ? "good" : vs50 < -3 ? "warn" : "neutral";
            String value = "50-day avg " + UiKit.fmtTarget(optDouble(metrics, "sma50"));
            String note = vs50 > 0
                    ? String.format(Locale.US, "Price is %.1f%% above its 50-day average. Short-term buyers are in control.", vs50)
                    : String.format(Locale.US, "Price is %.1f%% below its 50-day average. Short-term selling pressure is present.", Math.abs(vs50));
            rows.put(row("Price vs 50-day average", value, note, status));
        }

        if (Double.isFinite(vs200)) {
            String status = vs200 > 0 ? "good" : "bad";
            String value = "200-day avg " + UiKit.fmtTarget(optDouble(metrics, "sma200"));
            String note = vs200 > 0
                    ? String.format(Locale.US, "Price is %.1f%% above its 200-day average. The long trend supports accumulation.", vs200)
                    : String.format(Locale.US, "Price is %.1f%% below its 200-day average. Large buyers often wait for a trend repair.", Math.abs(vs200));
            rows.put(row("Price vs 200-day average", value, note, status));
        }

        if (Double.isFinite(upside) && Double.isFinite(target)) {
            String status = upside >= 10 ? "good" : upside >= 0 ? "neutral" : "warn";
            String note = String.format(Locale.US, "Average analyst target is %s, about %.0f%% %s today's price.",
                    UiKit.fmtTarget(target), Math.abs(upside), upside >= 0 ? "above" : "below");
            rows.put(row("Analyst view", UiKit.fmtSignedPct(upside), note, status));
        }

        if (Double.isFinite(pe) || Double.isFinite(pb)) {
            String value = (Double.isFinite(pe) ? String.format(Locale.US, "P/E %.1f", pe) : "")
                    + (Double.isFinite(pe) && Double.isFinite(pb) ? " · " : "")
                    + (Double.isFinite(pb) ? String.format(Locale.US, "P/B %.1f", pb) : "");
            String status = "neutral";
            String note;
            if (Double.isFinite(pe) && pe > 60) {
                note = "High P/E. The market expects strong future growth. A miss can hurt the price.";
                status = "warn";
            } else if (Double.isFinite(pe) && pe > 0 && pe < 18) {
                note = "Lower P/E. The market prices in less growth. Check why it is cheap.";
            } else {
                note = "Valuation is shown for context. A low score can still be an expensive stock.";
            }
            rows.put(row("Valuation", value, note, status));
        }

        String title;
        String summary;
        String tone;
        boolean trendUp = Double.isFinite(vs200) && vs200 > 0;
        boolean trendDown = Double.isFinite(vs200) && vs200 < 0 && (!Double.isFinite(vs50) || vs50 < 0);
        boolean institutionsGood = Double.isFinite(instPct) && instPct >= 20;

        if (score >= 70 && trendUp && (institutionsGood || !Double.isFinite(instPct))) {
            title = "Accumulation setup";
            tone = "good";
            summary = "Trend is up, the score is strong and large holders have a reason to stay. Large buyers often add on strength and on dips to the 50-day average.";
        } else if (trendDown && score < 45) {
            title = "Distribution risk";
            tone = "bad";
            summary = "Price is below both key averages and the score is weak. Large buyers are not defending this trend yet. Wait for the price to reclaim its 50-day average and the score to cross 70.";
        } else if (score >= 70) {
            title = "Strength with a watch point";
            tone = "good";
            summary = "The score is strong. Watch the 50-day and 200-day averages. A close below the 200-day average would weaken the institutional case.";
        } else if (score < 45) {
            title = "Low conviction";
            tone = "bad";
            summary = "The score is low today. Big funds avoid weak trends and weak profit growth. Wait for a better setup.";
        } else if (trendUp) {
            title = "Mixed signals, trend intact";
            tone = "neutral";
            summary = "The long trend is up, but the full score is not strong yet. Large buyers may wait for profit growth or analyst upgrades before adding.";
        } else {
            title = "Mixed signals";
            tone = "neutral";
            summary = "The data gives no clear institutional signal today. Wait for a higher score or a move above the 50-day average.";
        }

        JSONObject out = new JSONObject();
        try {
            out.put("title", title);
            out.put("summary", summary);
            out.put("tone", tone);
            out.put("rows", rows);
        } catch (Exception ignored) {
            // Plain values.
        }
        return out;
    }

    // Review for a stock the user already owns. Gives a clear action and price zones.
    static JSONObject holdingAdvice(JSONObject stock, double qty, double avgPrice) {
        JSONObject metrics = stock.optJSONObject("metrics");
        JSONObject analyst = stock.optJSONObject("analyst");
        double price = optDouble(stock, "price");
        int score = stock.optInt("score", 0);
        String verdict = stock.optString("verdict", "watch");
        double vs50 = optDouble(metrics, "priceVs50Pct");
        double vs200 = optDouble(metrics, "priceVs200Pct");
        double sma50 = optDouble(metrics, "sma50");
        double sma200 = optDouble(metrics, "sma200");
        double low52 = optDouble(metrics, "low52");
        double target = optDouble(analyst, "targetMean");
        double upside = optDouble(analyst, "upsidePct");

        double invested = avgPrice * qty;
        double value = price * qty;
        double pnl = value - invested;
        double pnlPct = avgPrice > 0 ? (price / avgPrice - 1) * 100 : 0;

        // Buy-more zone: near the 50-day average when price is above it, else near price.
        double zoneBase = price;
        if (Double.isFinite(sma50)) zoneBase = price >= sma50 ? sma50 : Math.min(price, sma50);
        double addLow = zoneBase * 0.985;
        double addHigh = zoneBase * 1.015;

        String action;
        String tone;
        String headline;
        String detail;
        String addLine;
        String riskLine;
        String targetLine;

        boolean trendBroken = verdict.equals("avoid") || (Double.isFinite(vs200) && vs200 < -5);
        if (trendBroken) {
            action = "AVOID AVERAGING";
            tone = "bad";
            headline = "Do not buy more now";
            detail = "Score is " + score + "/100 and the trend is weak. Averaging down here adds risk. Wait for the score to cross 70 and the price to move above its 200-day average.";
            addLine = "No add zone right now. Re-check after a close above " + UiKit.fmtTarget(sma200) + ".";
            double review = Double.isFinite(low52) ? Math.min(low52, price * 0.92) : price * 0.92;
            riskLine = "Risk review level: " + UiKit.fmtTarget(review) + " (near the 52-week low). Decide your exit before it reaches this level.";
        } else if (verdict.equals("strong") && (Double.isFinite(upside) ? upside >= 8 : true)) {
            action = "ADD ON DIPS";
            tone = "good";
            headline = "You can add in tranches";
            detail = "Score is " + score + "/100. The trend is healthy and the analyst target is above today's price. Add in 2–3 small tranches instead of one big buy.";
            addLine = "Add zone: " + UiKit.fmtTarget(addLow) + " – " + UiKit.fmtTarget(addHigh)
                    + " (near the 50-day average " + UiKit.fmtTarget(sma50) + ").";
            riskLine = "Re-check if price closes below the 200-day average " + UiKit.fmtTarget(sma200) + ".";
        } else if (verdict.equals("strong")) {
            action = "HOLD";
            tone = "neutral";
            headline = "Hold. Upside to target is small";
            detail = "Score is " + score + "/100, but the price is already close to the average analyst target. Add only on a clear pullback.";
            addLine = "Add zone on a pullback: " + UiKit.fmtTarget(addLow) + " – " + UiKit.fmtTarget(addHigh) + ".";
            riskLine = "Re-check if price closes below the 200-day average " + UiKit.fmtTarget(sma200) + ".";
        } else {
            action = "HOLD";
            tone = "warn";
            headline = "Hold. Do not average yet";
            detail = "Score is " + score + "/100. That is not strong enough for fresh buying. Wait for the score to cross 70 before you add more.";
            addLine = "Watch zone: " + UiKit.fmtTarget(zoneBase * 0.97) + " – " + UiKit.fmtTarget(zoneBase * 1.02)
                    + ". Add only after the score improves.";
            riskLine = "Re-check if price closes below the 200-day average " + UiKit.fmtTarget(sma200) + ".";
        }

        // A weak stock in deep profit: suggest booking part of the gain.
        if (pnlPct >= 25 && verdict.equals("avoid")) {
            action = "BOOK PARTIAL";
            tone = "warn";
            headline = "Consider booking part of your profit";
            detail = "You are up " + String.format(Locale.US, "%.0f%%", pnlPct) + " on this position, but the score is weak (" + score + "/100). Trimming part of the holding protects the gain.";
        }

        if (Double.isFinite(target) && Double.isFinite(upside)) {
            targetLine = "Analyst target " + UiKit.fmtTarget(target) + " (" + UiKit.fmtSignedPct(upside) + " from today).";
        } else {
            targetLine = "No analyst target is available for this stock right now.";
        }

        JSONObject out = new JSONObject();
        try {
            out.put("symbol", stock.optString("symbol", ""));
            out.put("action", action);
            out.put("tone", tone);
            out.put("headline", headline);
            out.put("detail", detail);
            out.put("addLine", addLine);
            out.put("riskLine", riskLine);
            out.put("targetLine", targetLine);
            out.put("invested", invested);
            out.put("value", value);
            out.put("pnl", pnl);
            out.put("pnlPct", pnlPct);
            out.put("price", price);
            out.put("score", score);
            out.put("verdict", verdict);
            out.put("sma50", sma50);
            out.put("sma200", sma200);
        } catch (Exception ignored) {
            // Plain values.
        }
        return out;
    }
}

package in.stocksathi.app;

import android.app.Activity;
import android.app.AlertDialog;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.text.Editable;
import android.text.InputType;
import android.text.TextWatcher;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.view.WindowManager;
import android.widget.AdapterView;
import android.widget.ArrayAdapter;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.Spinner;
import android.widget.TextView;
import android.widget.Toast;

import org.json.JSONArray;
import org.json.JSONObject;

import java.util.ArrayList;
import java.util.Iterator;
import java.util.List;
import java.util.Locale;

// My Stocks tab: the stocks the user really owns, with a rule-based second opinion.
final class HoldingsTab {
    interface Host {
        void openStock(JSONObject stock);
    }

    private final Activity activity;
    private final ScrollView scroll;
    private final LinearLayout content;
    private JSONArray stocks = new JSONArray();
    private Host host;

    HoldingsTab(Activity activity) {
        this.activity = activity;
        scroll = new ScrollView(activity);
        scroll.setBackgroundColor(UiKit.BG);
        scroll.setFillViewport(true);
        content = UiKit.vertical(activity);
        content.setPadding(UiKit.dp(activity, 14), UiKit.dp(activity, 12),
                UiKit.dp(activity, 14), UiKit.dp(activity, 28));
        scroll.addView(content, new ScrollView.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
    }

    View getView() {
        return scroll;
    }

    void render(JSONArray stocks, Host host) {
        this.stocks = stocks == null ? new JSONArray() : stocks;
        this.host = host;
        rebuild();
    }

    private void rebuild() {
        content.removeAllViews();
        JSONObject holdings = PortfolioStore.getHoldings(activity);

        double invested = 0;
        double value = 0;
        double scoreSum = 0;
        int scoreCount = 0;
        List<String> symbols = new ArrayList<>();
        Iterator<String> keys = holdings.keys();
        while (keys.hasNext()) {
            String symbol = keys.next();
            JSONObject item = holdings.optJSONObject(symbol);
            if (item == null) continue;
            double qty = item.optDouble("qty", 0);
            double avg = item.optDouble("avgPrice", 0);
            JSONObject stock = Research.findStock(this.stocks, symbol);
            double price = stock == null ? avg : stock.optDouble("price", avg);
            invested += qty * avg;
            value += qty * price;
            if (stock != null) {
                scoreSum += stock.optInt("score", 50) * (qty * price);
                scoreCount += (int) Math.max(1, Math.round(qty * price));
            }
            symbols.add(symbol);
        }
        double pnl = value - invested;
        double pnlPct = invested > 0 ? (value / invested - 1) * 100 : 0;
        int avgScore = scoreCount > 0 ? (int) Math.round(scoreSum / scoreCount) : 0;

        content.addView(buildHeader(value, invested, pnl, pnlPct, avgScore, symbols.size()));
        content.addView(UiKit.spacer(activity, 14));

        if (symbols.isEmpty()) {
            LinearLayout empty = UiKit.card(activity);
            empty.addView(UiKit.medium(activity, "Add your first real holding", 15, UiKit.INK));
            TextView text = UiKit.tv(activity,
                    "Enter the stocks you really own with your average buy price and quantity. PratiStock checks your position against live price, trend, analyst targets and institutional ownership. It then tells you if adding more makes sense, and at which price zone.",
                    12.5f, UiKit.MUTED, Typeface.NORMAL);
            text.setLineSpacing(0f, 1.18f);
            LinearLayout.LayoutParams textParams = UiKit.lp(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            textParams.topMargin = UiKit.dp(activity, 6);
            text.setLayoutParams(textParams);
            empty.addView(text);
            content.addView(empty);
        } else {
            for (String symbol : symbols) {
                JSONObject item = holdings.optJSONObject(symbol);
                if (item == null) continue;
                content.addView(buildHoldingCard(item));
                content.addView(UiKit.spacer(activity, 12));
            }
        }

        TextView note = UiKit.tv(activity,
                "The take is a rule-based reading of public data. It is not personal financial advice. It does not know your goals, taxes or risk. Your holdings stay on this phone only.",
                11, UiKit.MUTED, Typeface.NORMAL);
        note.setLineSpacing(0f, 1.18f);
        LinearLayout.LayoutParams noteParams = UiKit.lp(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        noteParams.topMargin = UiKit.dp(activity, 4);
        note.setLayoutParams(noteParams);
        content.addView(note);
    }

    private LinearLayout buildHeader(double value, double invested, double pnl, double pnlPct, int avgScore, int count) {
        LinearLayout card = UiKit.vertical(activity);
        card.setBackground(UiKit.gradientBg(
                new int[]{0xFF062E2B, 0xFF0B5E52, 0xFF0E8F78}, activity, 24));
        card.setElevation(UiKit.dp(activity, 4));
        int pad = UiKit.dp(activity, 18);
        card.setPadding(pad, pad, pad, pad);

        TextView eyebrow = UiKit.medium(activity, "MY REAL HOLDINGS · SECOND OPINION", 10, 0xCCFFFFFF);
        eyebrow.setLetterSpacing(0.12f);
        card.addView(eyebrow);

        TextView title = UiKit.bold(activity, "Your money. My honest take.", 20, Color.WHITE);
        LinearLayout.LayoutParams titleParams = UiKit.lp(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        titleParams.topMargin = UiKit.dp(activity, 8);
        title.setLayoutParams(titleParams);
        card.addView(title);

        TextView label = UiKit.tv(activity, "Current value of your holdings", 11.5f, 0xFFC7F5E6, Typeface.NORMAL);
        LinearLayout.LayoutParams labelParams = UiKit.lp(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        labelParams.topMargin = UiKit.dp(activity, 12);
        label.setLayoutParams(labelParams);
        card.addView(label);

        TextView valueView = UiKit.display(activity, count == 0 ? "₹0" : UiKit.fmtMoney(value), 30, Color.WHITE);
        LinearLayout.LayoutParams valueParams = UiKit.lp(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        valueParams.topMargin = UiKit.dp(activity, 4);
        valueView.setLayoutParams(valueParams);
        card.addView(valueView);

        LinearLayout stats = UiKit.horizontal(activity);
        stats.setGravity(Gravity.TOP);
        LinearLayout.LayoutParams statsParams = UiKit.lp(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        statsParams.topMargin = UiKit.dp(activity, 14);
        stats.setLayoutParams(statsParams);
        addStat(stats, "INVESTED", UiKit.fmtTarget(invested), Color.WHITE);
        addStat(stats, "P&L", count == 0 ? "—" : UiKit.fmtSignedMoney(pnl)
                        + " (" + UiKit.fmtSignedPct(pnlPct) + ")",
                pnl > 0.5 ? 0xFF86EFAC : pnl < -0.5 ? 0xFFFDA4AF : Color.WHITE);
        addStat(stats, "AVG SCORE", count == 0 ? "—" : avgScore + "/100",
                avgScore >= 70 ? 0xFF86EFAC : avgScore >= 45 && count > 0 ? 0xFFFDE68A : Color.WHITE);
        card.addView(stats);

        TextView add = UiKit.bold(activity, "+  Add a stock I own", 13.5f, 0xFF062E2B);
        add.setGravity(Gravity.CENTER);
        UiKit.pressable(add, UiKit.roundBg(Color.WHITE, activity, 1000), 0x33000000);
        add.setPadding(UiKit.dp(activity, 18), UiKit.dp(activity, 12), UiKit.dp(activity, 18), UiKit.dp(activity, 12));
        LinearLayout.LayoutParams addParams = UiKit.lp(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        addParams.topMargin = UiKit.dp(activity, 16);
        add.setLayoutParams(addParams);
        add.setOnClickListener(v -> openHoldingDialog(null));
        card.addView(add);
        return card;
    }

    private void addStat(LinearLayout row, String label, String value, int valueColor) {
        LinearLayout col = UiKit.vertical(activity);
        col.setLayoutParams(UiKit.lpWeight(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        col.addView(UiKit.bold(activity, value, 13, valueColor));
        TextView labelView = UiKit.medium(activity, label, 9, 0xFFA7E8D6);
        labelView.setLetterSpacing(0.06f);
        LinearLayout.LayoutParams lp = UiKit.lp(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        lp.topMargin = UiKit.dp(activity, 3);
        labelView.setLayoutParams(lp);
        col.addView(labelView);
        row.addView(col);
    }

    private LinearLayout buildHoldingCard(JSONObject item) {
        String symbol = item.optString("symbol", "");
        String name = item.optString("name", symbol);
        double qty = item.optDouble("qty", 0);
        double avg = item.optDouble("avgPrice", 0);
        JSONObject stock = Research.findStock(stocks, symbol);

        LinearLayout card = UiKit.card(activity);

        LinearLayout top = UiKit.horizontal(activity);
        LinearLayout idBlock = UiKit.vertical(activity);
        idBlock.setLayoutParams(UiKit.lpWeight(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        idBlock.addView(UiKit.bold(activity, name, 16, UiKit.INK));
        idBlock.addView(UiKit.tv(activity,
                UiKit.fmtQty(qty) + " shares · avg " + UiKit.fmtPrice(avg), 11.5f, UiKit.MUTED, Typeface.NORMAL));
        top.addView(idBlock);

        if (stock != null) {
            double price = stock.optDouble("price", avg);
            double pct = stock.optDouble("changePercent", 0);
            int pctColor = pct > 0.0001 ? UiKit.GOOD : pct < -0.0001 ? UiKit.BAD : UiKit.MUTED;
            LinearLayout priceBlock = UiKit.vertical(activity);
            priceBlock.setGravity(Gravity.END);
            TextView priceView = UiKit.bold(activity, UiKit.fmtPrice(price), 16, UiKit.INK);
            priceView.setGravity(Gravity.END);
            priceBlock.addView(priceView);
            TextView changeView = UiKit.medium(activity,
                    (pct > 0 ? "▲ " : pct < 0 ? "▼ " : "• ") + String.format(Locale.US, "%+.2f%%", pct),
                    11, pctColor);
            changeView.setGravity(Gravity.END);
            priceBlock.addView(changeView);
            top.addView(priceBlock);
        }
        card.addView(top);

        if (stock == null) {
            TextView wait = UiKit.tv(activity, "Live data for this stock is not loaded yet.", 12, UiKit.MUTED, Typeface.NORMAL);
            LinearLayout.LayoutParams waitParams = UiKit.lp(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            waitParams.topMargin = UiKit.dp(activity, 10);
            wait.setLayoutParams(waitParams);
            card.addView(wait);
            return card;
        }

        JSONObject advice = Research.holdingAdvice(stock, qty, avg);
        String tone = advice.optString("tone", "neutral");
        int toneColor = "good".equals(tone) ? UiKit.GOOD : "bad".equals(tone) ? UiKit.BAD
                : "warn".equals(tone) ? UiKit.WARN : UiKit.CYAN;
        int toneSoft = "good".equals(tone) ? UiKit.SOFT_GOOD : "bad".equals(tone) ? UiKit.SOFT_BAD
                : "warn".equals(tone) ? UiKit.SOFT_WARN : UiKit.SOFT_NEUTRAL;

        double pnl = advice.optDouble("pnl", 0);
        double pnlPct = advice.optDouble("pnlPct", 0);
        int pnlColor = pnl > 0.5 ? UiKit.GOOD : pnl < -0.5 ? UiKit.BAD : UiKit.MUTED;

        LinearLayout pnlRow = UiKit.horizontal(activity);
        LinearLayout.LayoutParams pnlParams = UiKit.lp(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        pnlParams.topMargin = UiKit.dp(activity, 12);
        pnlRow.setLayoutParams(pnlParams);
        TextView valueText = UiKit.tv(activity, "Value " + UiKit.fmtMoney(advice.optDouble("value", 0)), 12, UiKit.MUTED, Typeface.NORMAL);
        valueText.setLayoutParams(UiKit.lpWeight(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        pnlRow.addView(valueText);
        pnlRow.addView(UiKit.medium(activity,
                "P&L " + UiKit.fmtSignedMoney(pnl) + " (" + UiKit.fmtSignedPct(pnlPct) + ")", 12.5f, pnlColor));
        card.addView(pnlRow);

        // The take box.
        LinearLayout take = UiKit.vertical(activity);
        take.setBackground(UiKit.strokeBg(toneSoft, toneColor, activity, 16, 1));
        int tpad = UiKit.dp(activity, 13);
        take.setPadding(tpad, tpad, tpad, tpad);
        LinearLayout.LayoutParams takeParams = UiKit.lp(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        takeParams.topMargin = UiKit.dp(activity, 12);
        take.setLayoutParams(takeParams);

        LinearLayout takeHead = UiKit.horizontal(activity);
        TextView takeLabel = UiKit.medium(activity, "PRATISTOCK TAKE", 9.5f, toneColor);
        takeLabel.setLetterSpacing(0.1f);
        takeLabel.setLayoutParams(UiKit.lpWeight(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        takeHead.addView(takeLabel);
        takeHead.addView(UiKit.pill(activity, advice.optString("action", "HOLD"), toneColor, toneSoft, 10));
        take.addView(takeHead);

        TextView headline = UiKit.bold(activity, advice.optString("headline", ""), 15, UiKit.INK);
        LinearLayout.LayoutParams headlineParams = UiKit.lp(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        headlineParams.topMargin = UiKit.dp(activity, 8);
        headline.setLayoutParams(headlineParams);
        take.addView(headline);

        TextView detail = UiKit.tv(activity, advice.optString("detail", ""), 12.5f, UiKit.INK, Typeface.NORMAL);
        detail.setLineSpacing(0f, 1.18f);
        LinearLayout.LayoutParams detailParams = UiKit.lp(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        detailParams.topMargin = UiKit.dp(activity, 6);
        detail.setLayoutParams(detailParams);
        take.addView(detail);

        take.addView(adviceLine(advice.optString("addLine", ""), toneColor));
        take.addView(adviceLine(advice.optString("riskLine", ""), UiKit.MUTED));
        take.addView(adviceLine(advice.optString("targetLine", ""), UiKit.MUTED));
        card.addView(take);

        LinearLayout actions = UiKit.horizontal(activity);
        LinearLayout.LayoutParams actionsParams = UiKit.lp(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        actionsParams.topMargin = UiKit.dp(activity, 12);
        actions.setLayoutParams(actionsParams);

        TextView edit = UiKit.medium(activity, "Edit", 12, UiKit.INK);
        UiKit.pressable(edit, UiKit.roundBg(UiKit.SOFT_BG, activity, 1000), 0x33FFFFFF);
        edit.setPadding(UiKit.dp(activity, 14), UiKit.dp(activity, 8), UiKit.dp(activity, 14), UiKit.dp(activity, 8));
        edit.setOnClickListener(v -> openHoldingDialog(symbol));
        actions.addView(edit);
        actions.addView(UiKit.hSpacer(activity, 8));

        TextView remove = UiKit.medium(activity, "Remove", 12, UiKit.BAD);
        UiKit.pressable(remove, UiKit.roundBg(UiKit.SOFT_BAD, activity, 1000), 0x33FFFFFF);
        remove.setPadding(UiKit.dp(activity, 14), UiKit.dp(activity, 8), UiKit.dp(activity, 14), UiKit.dp(activity, 8));
        remove.setOnClickListener(v -> confirmRemove(symbol, name));
        actions.addView(remove);

        View filler = new View(activity);
        filler.setLayoutParams(UiKit.lpWeight(0, 1, 1f));
        actions.addView(filler);

        TextView details = UiKit.medium(activity, "Full details ›", 12, UiKit.BRAND);
        details.setPadding(UiKit.dp(activity, 8), UiKit.dp(activity, 8), UiKit.dp(activity, 4), UiKit.dp(activity, 8));
        details.setOnClickListener(v -> {
            if (host != null) host.openStock(stock);
        });
        actions.addView(details);
        card.addView(actions);
        return card;
    }

    private TextView adviceLine(String text, int color) {
        TextView line = UiKit.tv(activity, "• " + text, 12, color, Typeface.NORMAL);
        line.setLineSpacing(0f, 1.16f);
        LinearLayout.LayoutParams params = UiKit.lp(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        params.topMargin = UiKit.dp(activity, 7);
        line.setLayoutParams(params);
        return line;
    }

    private void confirmRemove(String symbol, String name) {
        new AlertDialog.Builder(activity)
                .setTitle("Remove " + name + "?")
                .setMessage("This removes the stock from your list on this phone. It does not sell anything at your broker.")
                .setNegativeButton("Cancel", null)
                .setPositiveButton("Remove", (dialog, which) -> {
                    PortfolioStore.removeHolding(activity, symbol);
                    rebuild();
                })
                .show();
    }

    private EditText numberInput(String hint, int inputType) {
        EditText input = new EditText(activity);
        input.setHint(hint);
        input.setInputType(inputType);
        input.setTextSize(15);
        input.setTextColor(UiKit.INK);
        input.setHintTextColor(UiKit.MUTED);
        input.setBackground(UiKit.strokeBg(UiKit.CARD_ALT, UiKit.LINE, activity, 14, 1));
        input.setPadding(UiKit.dp(activity, 14), UiKit.dp(activity, 12), UiKit.dp(activity, 14), UiKit.dp(activity, 12));
        return input;
    }

    private void openHoldingDialog(String editSymbol) {
        if (stocks.length() == 0) {
            Toast.makeText(activity, "Stock prices are not loaded yet.", Toast.LENGTH_SHORT).show();
            return;
        }
        boolean editing = editSymbol != null;
        JSONObject existing = editing ? PortfolioStore.getHoldings(activity).optJSONObject(editSymbol) : null;

        LinearLayout form = UiKit.vertical(activity);
        int pad = UiKit.dp(activity, 20);
        form.setPadding(pad, UiKit.dp(activity, 20), pad, pad);
        form.setBackgroundColor(UiKit.CARD);

        form.addView(UiKit.bold(activity, editing ? "Edit holding" : "Add a stock you own", 18, UiKit.INK));

        final String[] selectedSymbol = {editSymbol};
        final String[] selectedName = {editSymbol};
        TextView priceLine = UiKit.medium(activity, "", 12.5f, UiKit.ACCENT);
        LinearLayout.LayoutParams priceParams = UiKit.lp(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        priceParams.topMargin = UiKit.dp(activity, 12);
        priceLine.setLayoutParams(priceParams);

        if (!editing) {
            List<String> labels = new ArrayList<>();
            final List<String> syms = new ArrayList<>();
            for (int i = 0; i < stocks.length(); i++) {
                JSONObject stock = stocks.optJSONObject(i);
                if (stock == null) continue;
                syms.add(stock.optString("symbol", ""));
                labels.add(stock.optString("name", "") + "  ·  " + stock.optString("ticker", ""));
            }
            Spinner spinner = new Spinner(activity);
            ArrayAdapter<String> adapter = new ArrayAdapter<String>(activity, android.R.layout.simple_spinner_item, labels) {
                @Override
                public View getView(int position, View convertView, ViewGroup parent) {
                    TextView view = (TextView) super.getView(position, convertView, parent);
                    view.setTextColor(UiKit.INK);
                    view.setTextSize(14);
                    view.setPadding(UiKit.dp(activity, 8), UiKit.dp(activity, 10), UiKit.dp(activity, 8), UiKit.dp(activity, 10));
                    return view;
                }

                @Override
                public View getDropDownView(int position, View convertView, ViewGroup parent) {
                    TextView view = (TextView) super.getDropDownView(position, convertView, parent);
                    view.setTextColor(UiKit.INK);
                    view.setBackgroundColor(UiKit.CARD_ALT);
                    view.setTextSize(13.5f);
                    view.setPadding(UiKit.dp(activity, 12), UiKit.dp(activity, 12), UiKit.dp(activity, 12), UiKit.dp(activity, 12));
                    return view;
                }
            };
            spinner.setAdapter(adapter);
            spinner.setBackground(UiKit.strokeBg(UiKit.CARD_ALT, UiKit.LINE, activity, 14, 1));
            LinearLayout.LayoutParams spinnerParams = UiKit.lp(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            spinnerParams.topMargin = UiKit.dp(activity, 12);
            spinner.setLayoutParams(spinnerParams);
            spinner.setOnItemSelectedListener(new AdapterView.OnItemSelectedListener() {
                @Override
                public void onItemSelected(AdapterView<?> parent, View view, int position, long id) {
                    if (position < 0 || position >= syms.size()) return;
                    selectedSymbol[0] = syms.get(position);
                    JSONObject stock = Research.findStock(stocks, selectedSymbol[0]);
                    selectedName[0] = stock == null ? selectedSymbol[0] : stock.optString("name", selectedSymbol[0]);
                    double price = stock == null ? Double.NaN : stock.optDouble("price", Double.NaN);
                    priceLine.setText("Live price: " + UiKit.fmtPrice(price));
                }

                @Override
                public void onNothingSelected(AdapterView<?> parent) {}
            });
            form.addView(spinner);
            if (!syms.isEmpty()) {
                selectedSymbol[0] = syms.get(0);
                JSONObject first = Research.findStock(stocks, selectedSymbol[0]);
                selectedName[0] = first == null ? selectedSymbol[0] : first.optString("name", selectedSymbol[0]);
                double price = first == null ? Double.NaN : first.optDouble("price", Double.NaN);
                priceLine.setText("Live price: " + UiKit.fmtPrice(price));
            }
        } else {
            JSONObject stock = Research.findStock(stocks, editSymbol);
            selectedName[0] = stock == null ? editSymbol : stock.optString("name", editSymbol);
            TextView fixed = UiKit.bold(activity, selectedName[0], 15, UiKit.INK);
            LinearLayout.LayoutParams fixedParams = UiKit.lp(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            fixedParams.topMargin = UiKit.dp(activity, 12);
            fixed.setLayoutParams(fixedParams);
            form.addView(fixed);
            double price = stock == null ? Double.NaN : stock.optDouble("price", Double.NaN);
            priceLine.setText("Live price: " + UiKit.fmtPrice(price));
        }
        form.addView(priceLine);

        form.addView(UiKit.tv(activity, "Average buy price (₹)", 12, UiKit.MUTED, Typeface.NORMAL));
        EditText avgInput = numberInput("For example 1250.50", InputType.TYPE_CLASS_NUMBER | InputType.TYPE_NUMBER_FLAG_DECIMAL);
        LinearLayout.LayoutParams avgParams = UiKit.lp(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        avgParams.topMargin = UiKit.dp(activity, 5);
        avgInput.setLayoutParams(avgParams);
        if (existing != null) avgInput.setText(UiKit.fmtQty(existing.optDouble("avgPrice", 0)));
        form.addView(avgInput);

        TextView qtyLabel = UiKit.tv(activity, "Quantity (shares)", 12, UiKit.MUTED, Typeface.NORMAL);
        LinearLayout.LayoutParams qtyLabelParams = UiKit.lp(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        qtyLabelParams.topMargin = UiKit.dp(activity, 12);
        qtyLabel.setLayoutParams(qtyLabelParams);
        form.addView(qtyLabel);
        EditText qtyInput = numberInput("For example 25", InputType.TYPE_CLASS_NUMBER | InputType.TYPE_NUMBER_FLAG_DECIMAL);
        LinearLayout.LayoutParams qtyParams = UiKit.lp(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        qtyParams.topMargin = UiKit.dp(activity, 5);
        qtyInput.setLayoutParams(qtyParams);
        if (existing != null) qtyInput.setText(UiKit.fmtQty(existing.optDouble("qty", 0)));
        form.addView(qtyInput);

        AlertDialog dialog = new AlertDialog.Builder(activity)
                .setView(form)
                .setNegativeButton("Cancel", null)
                .setPositiveButton(editing ? "Update" : "Save", null)
                .create();
        dialog.setOnShowListener(d -> {
            dialog.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener(v -> {
                double avg = parseDouble(avgInput.getText().toString());
                double qty = parseDouble(qtyInput.getText().toString());
                if (!(avg > 0) || !(qty > 0)) {
                    Toast.makeText(activity, "Enter a valid average price and quantity.", Toast.LENGTH_LONG).show();
                    return;
                }
                if (selectedSymbol[0] == null || selectedSymbol[0].isEmpty()) {
                    Toast.makeText(activity, "Pick a stock first.", Toast.LENGTH_SHORT).show();
                    return;
                }
                PortfolioStore.saveHolding(activity, selectedSymbol[0], selectedName[0], qty, avg);
                dialog.dismiss();
                rebuild();
                Toast.makeText(activity, selectedSymbol[0] + " saved.", Toast.LENGTH_SHORT).show();
            });
        });
        dialog.show();
        if (dialog.getWindow() != null) {
            GradientDrawable bg = UiKit.roundBg(UiKit.CARD, activity, 22);
            dialog.getWindow().setBackgroundDrawable(bg);
            dialog.getWindow().setSoftInputMode(WindowManager.LayoutParams.SOFT_INPUT_STATE_VISIBLE);
        }
    }

    private static double parseDouble(String text) {
        try {
            return Double.parseDouble(text.trim());
        } catch (Exception ignored) {
            return Double.NaN;
        }
    }
}

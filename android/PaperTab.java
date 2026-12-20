package in.stocksathi.app;

import android.app.Activity;
import android.app.AlertDialog;
import android.graphics.Color;
import android.graphics.Typeface;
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

// Paper trading tab. Uses live prices from the dashboard and virtual cash only.
final class PaperTab {
    interface Host {
        void openStock(JSONObject stock);
    }

    private final Activity activity;
    private final ScrollView scroll;
    private final LinearLayout content;
    private JSONArray stocks = new JSONArray();
    private Host host;

    PaperTab(Activity activity) {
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
        JSONObject positions = PortfolioStore.getPaperPositions(activity);
        double cash = PortfolioStore.getPaperCash(activity);

        double invested = 0;
        double value = 0;
        List<String> symbols = new ArrayList<>();
        Iterator<String> keys = positions.keys();
        while (keys.hasNext()) {
            String symbol = keys.next();
            JSONObject pos = positions.optJSONObject(symbol);
            if (pos == null) continue;
            double qty = pos.optDouble("qty", 0);
            double avg = pos.optDouble("avgPrice", 0);
            JSONObject stock = Research.findStock(this.stocks, symbol);
            double price = stock == null ? avg : stock.optDouble("price", avg);
            invested += qty * avg;
            value += qty * price;
            symbols.add(symbol);
        }
        double total = value + cash;
        double pnl = value - invested;

        content.addView(buildHeader(total, invested, value, pnl, cash));
        content.addView(UiKit.spacer(activity, 14));

        // Holdings.
        LinearLayout holdHead = UiKit.horizontal(activity);
        TextView holdTitle = UiKit.bold(activity, "Paper holdings", 17, UiKit.INK);
        holdTitle.setLayoutParams(UiKit.lpWeight(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        holdHead.addView(holdTitle);
        holdHead.addView(UiKit.pill(activity, symbols.size() + (symbols.size() == 1 ? " stock" : " stocks"),
                UiKit.MUTED, UiKit.SOFT_BG, 10.5f));
        content.addView(holdHead);
        content.addView(UiKit.spacer(activity, 8));

        if (symbols.isEmpty()) {
            LinearLayout empty = UiKit.card(activity);
            empty.addView(UiKit.medium(activity, "No paper positions yet", 15, UiKit.INK));
            TextView text = UiKit.tv(activity,
                    "Tap Buy / Sell and pick any of the 200 stocks. Trades use live NSE prices and virtual cash. Your real money is never used.",
                    12.5f, UiKit.MUTED, Typeface.NORMAL);
            text.setLineSpacing(0f, 1.18f);
            LinearLayout.LayoutParams textParams = UiKit.lp(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            textParams.topMargin = UiKit.dp(activity, 6);
            text.setLayoutParams(textParams);
            empty.addView(text);
            content.addView(empty);
        } else {
            for (String symbol : symbols) {
                JSONObject pos = positions.optJSONObject(symbol);
                if (pos == null) continue;
                content.addView(buildPositionCard(pos));
                content.addView(UiKit.spacer(activity, 10));
            }
        }

        // Trade history.
        JSONArray trades = PortfolioStore.getTrades(activity);
        if (trades.length() > 0) {
            content.addView(UiKit.spacer(activity, 6));
            content.addView(UiKit.bold(activity, "Recent paper trades", 17, UiKit.INK));
            content.addView(UiKit.spacer(activity, 8));
            LinearLayout history = UiKit.card(activity);
            int count = Math.min(8, trades.length());
            for (int i = 0; i < count; i++) {
                JSONObject trade = trades.optJSONObject(i);
                if (trade == null) continue;
                if (i > 0) {
                    View divider = UiKit.divider(activity);
                    LinearLayout.LayoutParams divParams = UiKit.lp(ViewGroup.LayoutParams.MATCH_PARENT, Math.max(1, UiKit.dp(activity, 1)));
                    divParams.topMargin = UiKit.dp(activity, 10);
                    divParams.bottomMargin = UiKit.dp(activity, 10);
                    divider.setLayoutParams(divParams);
                    history.addView(divider);
                }
                LinearLayout row = UiKit.horizontal(activity);
                boolean buy = "BUY".equals(trade.optString("side", "BUY"));
                TextView side = UiKit.pill(activity, trade.optString("side", "BUY"),
                        buy ? UiKit.GOOD : UiKit.BAD, buy ? UiKit.SOFT_GOOD : UiKit.SOFT_BAD, 10);
                row.addView(side);
                LinearLayout body = UiKit.vertical(activity);
                LinearLayout.LayoutParams bodyParams = UiKit.lpWeight(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
                bodyParams.leftMargin = UiKit.dp(activity, 10);
                body.setLayoutParams(bodyParams);
                body.addView(UiKit.medium(activity, trade.optString("name", trade.optString("symbol", "")), 13, UiKit.INK));
                String meta = UiKit.fmtQty(trade.optDouble("qty", 0)) + " @ " + UiKit.fmtPrice(trade.optDouble("price", 0))
                        + " · " + UiKit.fmtDateTime(new java.util.Date(trade.optLong("at", 0)).toInstant().toString());
                body.addView(UiKit.tv(activity, meta, 11, UiKit.MUTED, Typeface.NORMAL));
                row.addView(body);
                history.addView(row);
            }
            content.addView(history);
        }

        TextView note = UiKit.tv(activity,
                "Paper trading is a practice tool. Orders fill at the last loaded price, not at an exchange. No real order is placed.",
                11, UiKit.MUTED, Typeface.NORMAL);
        note.setLineSpacing(0f, 1.18f);
        LinearLayout.LayoutParams noteParams = UiKit.lp(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        noteParams.topMargin = UiKit.dp(activity, 14);
        note.setLayoutParams(noteParams);
        content.addView(note);
    }

    private LinearLayout buildHeader(double total, double invested, double value, double pnl, double cash) {
        LinearLayout card = UiKit.vertical(activity);
        card.setBackground(UiKit.gradientBg(UiKit.GRADIENT_BRAND, activity, 24));
        card.setElevation(UiKit.dp(activity, 4));
        int pad = UiKit.dp(activity, 18);
        card.setPadding(pad, pad, pad, pad);

        TextView eyebrow = UiKit.medium(activity, "PAPER TRADING · VIRTUAL MONEY", 10, 0xCCFFFFFF);
        eyebrow.setLetterSpacing(0.12f);
        card.addView(eyebrow);

        TextView label = UiKit.tv(activity, "Total paper value", 12, 0xFFD9D6FF, Typeface.NORMAL);
        LinearLayout.LayoutParams labelParams = UiKit.lp(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        labelParams.topMargin = UiKit.dp(activity, 12);
        label.setLayoutParams(labelParams);
        card.addView(label);

        TextView totalView = UiKit.display(activity, UiKit.fmtMoney(total), 31, Color.WHITE);
        LinearLayout.LayoutParams totalParams = UiKit.lp(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        totalParams.topMargin = UiKit.dp(activity, 4);
        totalView.setLayoutParams(totalParams);
        card.addView(totalView);

        LinearLayout stats = UiKit.horizontal(activity);
        stats.setGravity(Gravity.TOP);
        LinearLayout.LayoutParams statsParams = UiKit.lp(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        statsParams.topMargin = UiKit.dp(activity, 16);
        stats.setLayoutParams(statsParams);
        addStat(stats, "INVESTED", UiKit.fmtTarget(invested), Color.WHITE);
        addStat(stats, "P&L", UiKit.fmtSignedMoney(pnl),
                pnl > 0.5 ? 0xFF86EFAC : pnl < -0.5 ? 0xFFFDA4AF : Color.WHITE);
        addStat(stats, "CASH", UiKit.fmtTarget(cash), Color.WHITE);
        card.addView(stats);

        LinearLayout buttons = UiKit.horizontal(activity);
        LinearLayout.LayoutParams btnParams = UiKit.lp(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        btnParams.topMargin = UiKit.dp(activity, 16);
        buttons.setLayoutParams(btnParams);

        TextView trade = UiKit.bold(activity, "Buy / Sell", 13.5f, 0xFF1B1440);
        trade.setGravity(Gravity.CENTER);
        trade.setBackground(UiKit.roundBg(Color.WHITE, activity, 1000));
        UiKit.pressable(trade, UiKit.roundBg(Color.WHITE, activity, 1000), 0x33000000);
        trade.setPadding(UiKit.dp(activity, 18), UiKit.dp(activity, 12), UiKit.dp(activity, 18), UiKit.dp(activity, 12));
        trade.setLayoutParams(UiKit.lpWeight(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        trade.setOnClickListener(v -> openTradeDialog(null, "BUY"));
        buttons.addView(trade);

        buttons.addView(UiKit.hSpacer(activity, 10));

        TextView reset = UiKit.bold(activity, "Reset", 13.5f, Color.WHITE);
        reset.setGravity(Gravity.CENTER);
        UiKit.pressable(reset, UiKit.strokeBg(0x22FFFFFF, 0x55FFFFFF, activity, 1000, 1), 0x33FFFFFF);
        reset.setPadding(UiKit.dp(activity, 18), UiKit.dp(activity, 12), UiKit.dp(activity, 18), UiKit.dp(activity, 12));
        reset.setOnClickListener(v -> confirmReset());
        buttons.addView(reset);
        card.addView(buttons);
        return card;
    }

    private void addStat(LinearLayout row, String label, String value, int valueColor) {
        LinearLayout col = UiKit.vertical(activity);
        col.setLayoutParams(UiKit.lpWeight(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        TextView valueView = UiKit.bold(activity, value, 14, valueColor);
        col.addView(valueView);
        TextView labelView = UiKit.medium(activity, label, 9, 0xFFC7C3FF);
        labelView.setLetterSpacing(0.06f);
        LinearLayout.LayoutParams lp = UiKit.lp(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        lp.topMargin = UiKit.dp(activity, 3);
        labelView.setLayoutParams(lp);
        col.addView(labelView);
        row.addView(col);
    }

    private LinearLayout buildPositionCard(JSONObject pos) {
        String symbol = pos.optString("symbol", "");
        String name = pos.optString("name", symbol);
        double qty = pos.optDouble("qty", 0);
        double avg = pos.optDouble("avgPrice", 0);
        JSONObject stock = Research.findStock(stocks, symbol);
        double price = stock == null ? avg : stock.optDouble("price", avg);
        double value = qty * price;
        double pnl = (price - avg) * qty;
        double pnlPct = avg > 0 ? (price / avg - 1) * 100 : 0;
        int pnlColor = pnl > 0.5 ? UiKit.GOOD : pnl < -0.5 ? UiKit.BAD : UiKit.MUTED;

        LinearLayout card = UiKit.card(activity);
        LinearLayout top = UiKit.horizontal(activity);
        LinearLayout idBlock = UiKit.vertical(activity);
        idBlock.setLayoutParams(UiKit.lpWeight(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        idBlock.addView(UiKit.bold(activity, name, 15.5f, UiKit.INK));
        idBlock.addView(UiKit.tv(activity,
                UiKit.fmtQty(qty) + " shares @ avg " + UiKit.fmtPrice(avg), 11.5f, UiKit.MUTED, Typeface.NORMAL));
        top.addView(idBlock);

        LinearLayout valueBlock = UiKit.vertical(activity);
        valueBlock.setGravity(Gravity.END);
        TextView valueView = UiKit.bold(activity, UiKit.fmtMoney(value), 15.5f, UiKit.INK);
        valueView.setGravity(Gravity.END);
        valueBlock.addView(valueView);
        TextView pnlView = UiKit.medium(activity,
                UiKit.fmtSignedMoney(pnl) + " (" + UiKit.fmtSignedPct(pnlPct) + ")", 11.5f, pnlColor);
        pnlView.setGravity(Gravity.END);
        valueBlock.addView(pnlView);
        top.addView(valueBlock);
        card.addView(top);

        LinearLayout actions = UiKit.horizontal(activity);
        LinearLayout.LayoutParams actionsParams = UiKit.lp(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        actionsParams.topMargin = UiKit.dp(activity, 12);
        actions.setLayoutParams(actionsParams);

        TextView ltp = UiKit.tv(activity, "Live price " + UiKit.fmtPrice(price), 11.5f, UiKit.MUTED, Typeface.NORMAL);
        ltp.setLayoutParams(UiKit.lpWeight(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        actions.addView(ltp);

        TextView buy = UiKit.medium(activity, "Buy more", 12, UiKit.GOOD);
        buy.setBackground(UiKit.roundBg(UiKit.SOFT_GOOD, activity, 1000));
        UiKit.pressable(buy, UiKit.roundBg(UiKit.SOFT_GOOD, activity, 1000), 0x33FFFFFF);
        buy.setPadding(UiKit.dp(activity, 12), UiKit.dp(activity, 7), UiKit.dp(activity, 12), UiKit.dp(activity, 7));
        buy.setOnClickListener(v -> openTradeDialog(symbol, "BUY"));
        actions.addView(buy);
        actions.addView(UiKit.hSpacer(activity, 8));

        TextView sell = UiKit.medium(activity, "Sell", 12, UiKit.BAD);
        sell.setBackground(UiKit.roundBg(UiKit.SOFT_BAD, activity, 1000));
        UiKit.pressable(sell, UiKit.roundBg(UiKit.SOFT_BAD, activity, 1000), 0x33FFFFFF);
        sell.setPadding(UiKit.dp(activity, 14), UiKit.dp(activity, 7), UiKit.dp(activity, 14), UiKit.dp(activity, 7));
        sell.setOnClickListener(v -> openTradeDialog(symbol, "SELL"));
        actions.addView(sell);
        card.addView(actions);

        if (stock != null) {
            card.setOnClickListener(v -> {
                if (host != null) host.openStock(stock);
            });
        }
        return card;
    }

    private void confirmReset() {
        new AlertDialog.Builder(activity)
                .setTitle("Reset paper account?")
                .setMessage("This removes all paper positions and trades. Your paper cash goes back to ₹10,00,000.")
                .setNegativeButton("Cancel", null)
                .setPositiveButton("Reset", (dialog, which) -> {
                    PortfolioStore.resetPaper(activity);
                    rebuild();
                    Toast.makeText(activity, "Paper account reset to ₹10,00,000.", Toast.LENGTH_SHORT).show();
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

    private void openTradeDialog(String presetSymbol, String presetSide) {
        if (stocks.length() == 0) {
            Toast.makeText(activity, "Stock prices are not loaded yet.", Toast.LENGTH_SHORT).show();
            return;
        }
        LinearLayout form = UiKit.vertical(activity);
        int pad = UiKit.dp(activity, 20);
        form.setPadding(pad, pad, pad, pad);
        form.addView(UiKit.bold(activity, "Paper trade", 18, UiKit.INK));
        TextView subTitle = UiKit.tv(activity, "Uses live price and virtual cash only.", 11.5f, UiKit.MUTED, Typeface.NORMAL);
        LinearLayout.LayoutParams subTitleParams = UiKit.lp(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        subTitleParams.topMargin = UiKit.dp(activity, 4);
        subTitle.setLayoutParams(subTitleParams);
        form.addView(subTitle);

        final String[] selectedSymbol = {presetSymbol};
        final String[] selectedName = {presetSymbol};
        final boolean[] isBuy = {"BUY".equals(presetSide)};

        // Buy / Sell switch.
        LinearLayout sideRow = UiKit.horizontal(activity);
        TextView buyChip = UiKit.bold(activity, "BUY", 13, Color.WHITE);
        buyChip.setGravity(Gravity.CENTER);
        buyChip.setLayoutParams(UiKit.lpWeight(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        TextView sellChip = UiKit.bold(activity, "SELL", 13, Color.WHITE);
        sellChip.setGravity(Gravity.CENTER);
        sellChip.setLayoutParams(UiKit.lpWeight(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));

        Runnable paintSide = () -> {
            int buyBg = isBuy[0] ? UiKit.GOOD : UiKit.CARD_ALT;
            int sellBg = isBuy[0] ? UiKit.CARD_ALT : UiKit.BAD;
            UiKit.pressable(buyChip, UiKit.roundBg(buyBg, activity, 12), 0x33FFFFFF);
            UiKit.pressable(sellChip, UiKit.roundBg(sellBg, activity, 12), 0x33FFFFFF);
            buyChip.setPadding(0, UiKit.dp(activity, 11), 0, UiKit.dp(activity, 11));
            sellChip.setPadding(0, UiKit.dp(activity, 11), 0, UiKit.dp(activity, 11));
            buyChip.setTextColor(isBuy[0] ? 0xFF06251C : UiKit.MUTED);
            sellChip.setTextColor(isBuy[0] ? UiKit.MUTED : Color.WHITE);
        };
        buyChip.setOnClickListener(v -> {
            isBuy[0] = true;
            paintSide.run();
        });
        sellChip.setOnClickListener(v -> {
            isBuy[0] = false;
            paintSide.run();
        });
        sideRow.addView(buyChip);
        sideRow.addView(UiKit.hSpacer(activity, 8));
        sideRow.addView(sellChip);
        form.addView(sideRow);
        paintSide.run();

        // Stock picker.
        TextView priceLine = UiKit.medium(activity, "", 12.5f, UiKit.ACCENT);
        LinearLayout.LayoutParams priceParams = UiKit.lp(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        priceParams.topMargin = UiKit.dp(activity, 12);
        priceLine.setLayoutParams(priceParams);

        if (presetSymbol == null) {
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
            JSONObject stock = Research.findStock(stocks, presetSymbol);
            selectedName[0] = stock == null ? presetSymbol : stock.optString("name", presetSymbol);
            TextView fixed = UiKit.bold(activity, selectedName[0], 15, UiKit.INK);
            LinearLayout.LayoutParams fixedParams = UiKit.lp(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            fixedParams.topMargin = UiKit.dp(activity, 12);
            fixed.setLayoutParams(fixedParams);
            form.addView(fixed);
            double price = stock == null ? Double.NaN : stock.optDouble("price", Double.NaN);
            priceLine.setText("Live price: " + UiKit.fmtPrice(price));
        }
        form.addView(priceLine);

        EditText qtyInput = numberInput("Quantity", InputType.TYPE_CLASS_NUMBER | InputType.TYPE_NUMBER_FLAG_DECIMAL);
        LinearLayout.LayoutParams qtyParams = UiKit.lp(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        qtyParams.topMargin = UiKit.dp(activity, 12);
        qtyInput.setLayoutParams(qtyParams);
        form.addView(qtyInput);

        TextView orderLine = UiKit.tv(activity, "Order value: —", 12, UiKit.MUTED, Typeface.NORMAL);
        LinearLayout.LayoutParams orderParams = UiKit.lp(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        orderParams.topMargin = UiKit.dp(activity, 10);
        orderLine.setLayoutParams(orderParams);
        form.addView(orderLine);

        qtyInput.addTextChangedListener(new TextWatcher() {
            @Override public void beforeTextChanged(CharSequence s, int start, int count, int after) {}
            @Override public void onTextChanged(CharSequence s, int start, int before, int count) {}
            @Override public void afterTextChanged(Editable s) {
                JSONObject stock = Research.findStock(stocks, selectedSymbol[0]);
                double price = stock == null ? Double.NaN : stock.optDouble("price", Double.NaN);
                double qty = parseDouble(s.toString());
                if (Double.isFinite(price) && qty > 0) {
                    orderLine.setText("Order value: " + UiKit.fmtMoney(qty * price));
                } else {
                    orderLine.setText("Order value: —");
                }
            }
        });

        AlertDialog dialog = new AlertDialog.Builder(activity)
                .setView(form)
                .setNegativeButton("Cancel", null)
                .setPositiveButton("Confirm", null)
                .create();
        dialog.setOnShowListener(d -> dialog.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener(v -> {
            JSONObject stock = Research.findStock(stocks, selectedSymbol[0]);
            if (stock == null) {
                Toast.makeText(activity, "Pick a stock first.", Toast.LENGTH_SHORT).show();
                return;
            }
            double qty = parseDouble(qtyInput.getText().toString());
            double price = stock.optDouble("price", Double.NaN);
            String error = isBuy[0]
                    ? PortfolioStore.buyPaper(activity, selectedSymbol[0], selectedName[0], qty, price)
                    : PortfolioStore.sellPaper(activity, selectedSymbol[0], qty, price);
            if (error != null) {
                Toast.makeText(activity, error, Toast.LENGTH_LONG).show();
                return;
            }
            dialog.dismiss();
            rebuild();
            Toast.makeText(activity,
                    (isBuy[0] ? "Paper buy: " : "Paper sell: ") + UiKit.fmtQty(qty) + " " + selectedSymbol[0]
                            + " @ " + UiKit.fmtPrice(price),
                    Toast.LENGTH_SHORT).show();
        }));
        dialog.show();
        if (dialog.getWindow() != null) {
            dialog.getWindow().setBackgroundDrawable(UiKit.roundBg(UiKit.CARD, activity, 22));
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

package in.stocksathi.app;

import android.content.Context;
import android.graphics.Color;
import android.graphics.Typeface;
import android.text.TextUtils;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.BaseAdapter;
import android.widget.LinearLayout;
import android.widget.TextView;

import org.json.JSONArray;
import org.json.JSONObject;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

final class StockAdapter extends BaseAdapter {
    interface OnStockClick {
        void onClick(JSONObject stock);
    }

    private static final class Holder {
        TextView name;
        TextView meta;
        TextView score;
        TextView verdict;
        TextView price;
        TextView change;
    }

    private final Context context;
    private final List<JSONObject> all = new ArrayList<>();
    private final List<JSONObject> shown = new ArrayList<>();
    private final OnStockClick listener;

    StockAdapter(Context context, JSONArray stocks, OnStockClick listener) {
        this.context = context;
        this.listener = listener;
        if (stocks != null) {
            for (int i = 0; i < stocks.length(); i++) {
                JSONObject stock = stocks.optJSONObject(i);
                if (stock != null) all.add(stock);
            }
        }
        shown.addAll(all);
    }

    void setFilter(String query, String verdict, String cap) {
        String q = query == null ? "" : query.trim().toLowerCase(Locale.ROOT);
        String wanted = verdict == null ? "all" : verdict;
        String wantedCap = cap == null ? "all" : cap;
        shown.clear();
        for (JSONObject stock : all) {
            if (!"all".equals(wanted) && !wanted.equals(stock.optString("verdict", ""))) continue;
            if (!"all".equals(wantedCap) && !wantedCap.equals(stock.optString("cap", "large"))) continue;
            if (!q.isEmpty()) {
                String haystack = (stock.optString("name", "") + " "
                        + stock.optString("ticker", "") + " "
                        + stock.optString("sector", "") + " "
                        + UiKit.capLabel(stock.optString("cap", "large"))).toLowerCase(Locale.ROOT);
                if (!haystack.contains(q)) continue;
            }
            shown.add(stock);
        }
        notifyDataSetChanged();
    }

    @Override
    public int getCount() {
        return shown.size();
    }

    @Override
    public JSONObject getItem(int position) {
        return shown.get(position);
    }

    @Override
    public long getItemId(int position) {
        return position;
    }

    @Override
    public View getView(int position, View convertView, ViewGroup parent) {
        Holder holder;
        LinearLayout row;
        if (convertView instanceof LinearLayout && convertView.getTag() instanceof Holder) {
            row = (LinearLayout) convertView;
            holder = (Holder) row.getTag();
        } else {
            row = new LinearLayout(context);
            row.setOrientation(LinearLayout.HORIZONTAL);
            row.setGravity(Gravity.CENTER_VERTICAL);
            int padH = UiKit.dp(context, 14);
            int padV = UiKit.dp(context, 13);
            row.setPadding(padH, padV, padH, padV);
            row.setBackgroundColor(Color.TRANSPARENT);
            row.setMinimumHeight(UiKit.dp(context, 74));

            holder = new Holder();

            LinearLayout nameBlock = UiKit.vertical(context);
            nameBlock.setLayoutParams(UiKit.lpWeight(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
            holder.name = UiKit.bold(context, "Stock", 15, UiKit.INK);
            holder.name.setSingleLine(true);
            holder.name.setEllipsize(TextUtils.TruncateAt.END);
            holder.meta = UiKit.tv(context, "NSE", 11.5f, UiKit.MUTED, Typeface.NORMAL);
            holder.meta.setSingleLine(true);
            holder.meta.setEllipsize(TextUtils.TruncateAt.END);
            LinearLayout.LayoutParams metaParams = UiKit.lp(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            metaParams.topMargin = UiKit.dp(context, 4);
            holder.meta.setLayoutParams(metaParams);
            nameBlock.addView(holder.name);
            nameBlock.addView(holder.meta);

            LinearLayout scoreBlock = UiKit.vertical(context);
            scoreBlock.setGravity(Gravity.CENTER);
            LinearLayout.LayoutParams scoreBlockParams = UiKit.lp(UiKit.dp(context, 54), ViewGroup.LayoutParams.WRAP_CONTENT);
            scoreBlock.setLayoutParams(scoreBlockParams);
            holder.score = UiKit.bold(context, "0", 17, UiKit.BRAND);
            holder.score.setGravity(Gravity.CENTER);
            holder.score.setBackground(UiKit.roundBg(UiKit.SOFT_BG, context, 12));
            holder.score.setPadding(UiKit.dp(context, 9), UiKit.dp(context, 6), UiKit.dp(context, 9), UiKit.dp(context, 6));
            scoreBlock.addView(holder.score);
            holder.verdict = UiKit.medium(context, "Watch", 9.5f, UiKit.MUTED);
            holder.verdict.setGravity(Gravity.CENTER);
            LinearLayout.LayoutParams verdictParams = UiKit.lp(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            verdictParams.topMargin = UiKit.dp(context, 4);
            holder.verdict.setLayoutParams(verdictParams);
            scoreBlock.addView(holder.verdict);

            LinearLayout.LayoutParams scoreParams = (LinearLayout.LayoutParams) scoreBlock.getLayoutParams();
            scoreParams.leftMargin = UiKit.dp(context, 8);
            scoreParams.rightMargin = UiKit.dp(context, 10);

            LinearLayout right = UiKit.vertical(context);
            right.setGravity(Gravity.END);
            right.setLayoutParams(UiKit.lp(UiKit.dp(context, 92), ViewGroup.LayoutParams.WRAP_CONTENT));
            holder.price = UiKit.bold(context, "—", 14.5f, UiKit.INK);
            holder.price.setGravity(Gravity.END);
            holder.change = UiKit.medium(context, "—", 11, UiKit.MUTED);
            holder.change.setGravity(Gravity.END);
            LinearLayout.LayoutParams changeParams = UiKit.lp(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            changeParams.topMargin = UiKit.dp(context, 4);
            holder.change.setLayoutParams(changeParams);
            right.addView(holder.price);
            right.addView(holder.change);

            row.addView(nameBlock);
            row.addView(scoreBlock);
            row.addView(right);
            row.setTag(holder);
        }

        final JSONObject stock = getItem(position);
        holder.name.setText(stock.optString("name", stock.optString("ticker", "Stock")));
        holder.meta.setText(stock.optString("ticker", "") + " · " + UiKit.capLabel(stock.optString("cap", "large"))
                + " · " + stock.optString("sector", ""));
        String verdict = stock.optString("verdict", "watch");
        holder.score.setText(String.valueOf(stock.optInt("score", 0)));
        holder.score.setTextColor(UiKit.verdictColor(verdict));
        holder.score.setBackground(UiKit.roundBg(UiKit.verdictSoft(verdict), context, 12));
        holder.verdict.setText(stock.optString("verdictLabel", "Watch it"));
        holder.verdict.setTextColor(UiKit.verdictColor(verdict));
        holder.price.setText(UiKit.fmtPrice(stock.optDouble("price", Double.NaN)));

        double pct = stock.optDouble("changePercent", 0);
        int changeColor = pct > 0.0001 ? UiKit.GOOD : pct < -0.0001 ? UiKit.BAD : UiKit.MUTED;
        String arrow = pct > 0.0001 ? "▲" : pct < -0.0001 ? "▼" : "•";
        holder.change.setText(arrow + " " + String.format(Locale.US, "%+.2f%%", pct));
        holder.change.setTextColor(changeColor);

        row.setOnClickListener(v -> {
            if (listener != null) listener.onClick(stock);
        });
        return row;
    }
}

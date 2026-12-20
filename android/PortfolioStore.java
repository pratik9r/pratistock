package in.stocksathi.app;

import android.content.Context;
import android.content.SharedPreferences;

import org.json.JSONArray;
import org.json.JSONObject;

// Local storage for paper trading, real holdings and the fingerprint setting.
// Nothing leaves the phone. No account and no broker connection are used.
final class PortfolioStore {
    private static final String PREFS = "pratistock_store_v1";
    private static final String KEY_CASH = "paper_cash";
    private static final String KEY_PAPER = "paper_positions";
    private static final String KEY_TRADES = "paper_trades";
    private static final String KEY_HOLDINGS = "real_holdings";
    private static final String KEY_LOCK = "fingerprint_lock";
    static final double START_CASH = 1000000.0;

    private static SharedPreferences prefs(Context context) {
        return context.getApplicationContext().getSharedPreferences(PREFS, Context.MODE_PRIVATE);
    }

    private static JSONObject readObject(SharedPreferences p, String key) {
        try {
            String raw = p.getString(key, "{}");
            return raw == null ? new JSONObject() : new JSONObject(raw);
        } catch (Exception ignored) {
            return new JSONObject();
        }
    }

    private static JSONArray readArray(SharedPreferences p, String key) {
        try {
            String raw = p.getString(key, "[]");
            return raw == null ? new JSONArray() : new JSONArray(raw);
        } catch (Exception ignored) {
            return new JSONArray();
        }
    }

    // ---------- Paper trading ----------

    static double getPaperCash(Context context) {
        SharedPreferences p = prefs(context);
        try {
            return Double.parseDouble(p.getString(KEY_CASH, String.valueOf(START_CASH)));
        } catch (Exception ignored) {
            return START_CASH;
        }
    }

    static JSONObject getPaperPositions(Context context) {
        return readObject(prefs(context), KEY_PAPER);
    }

    static JSONArray getTrades(Context context) {
        return readArray(prefs(context), KEY_TRADES);
    }

    // Returns null on success, or a short user-facing error message.
    static String buyPaper(Context context, String symbol, String name, double qty, double price) {
        if (qty <= 0 || !Double.isFinite(qty)) return "Enter a quantity above 0.";
        if (!(price > 0) || !Double.isFinite(price)) return "Live price is not available.";
        double cost = qty * price;
        double cash = getPaperCash(context);
        if (cost > cash + 0.005) {
            return "Not enough paper cash. You have " + UiKit.fmtTarget(cash) + ".";
        }
        SharedPreferences p = prefs(context);
        JSONObject positions = readObject(p, KEY_PAPER);
        try {
            JSONObject pos = positions.optJSONObject(symbol);
            double oldQty = pos == null ? 0 : pos.optDouble("qty", 0);
            double oldAvg = pos == null ? 0 : pos.optDouble("avgPrice", 0);
            double newQty = oldQty + qty;
            double newAvg = newQty > 0 ? (oldQty * oldAvg + qty * price) / newQty : price;
            JSONObject next = new JSONObject();
            next.put("symbol", symbol);
            next.put("name", name == null ? symbol : name);
            next.put("qty", newQty);
            next.put("avgPrice", newAvg);
            positions.put(symbol, next);
            p.edit()
                    .putString(KEY_CASH, String.valueOf(cash - cost))
                    .putString(KEY_PAPER, positions.toString())
                    .apply();
            addTrade(p, symbol, name, "BUY", qty, price);
            return null;
        } catch (Exception error) {
            return "Could not save the paper trade.";
        }
    }

    static String sellPaper(Context context, String symbol, double qty, double price) {
        if (qty <= 0 || !Double.isFinite(qty)) return "Enter a quantity above 0.";
        if (!(price > 0) || !Double.isFinite(price)) return "Live price is not available.";
        SharedPreferences p = prefs(context);
        JSONObject positions = readObject(p, KEY_PAPER);
        JSONObject pos = positions.optJSONObject(symbol);
        double held = pos == null ? 0 : pos.optDouble("qty", 0);
        if (held <= 0) return "You do not hold this stock in paper trading.";
        if (qty > held + 0.0001) return "You only hold " + UiKit.fmtQty(held) + " shares.";
        try {
            double remain = held - qty;
            String name = pos.optString("name", symbol);
            if (remain <= 0.0001) {
                positions.remove(symbol);
            } else {
                pos.put("qty", remain);
                positions.put(symbol, pos);
            }
            double cash = getPaperCash(context) + qty * price;
            p.edit()
                    .putString(KEY_CASH, String.valueOf(cash))
                    .putString(KEY_PAPER, positions.toString())
                    .apply();
            addTrade(p, symbol, name, "SELL", qty, price);
            return null;
        } catch (Exception error) {
            return "Could not save the paper trade.";
        }
    }

    private static void addTrade(SharedPreferences p, String symbol, String name, String side, double qty, double price) {
        JSONArray trades = readArray(p, KEY_TRADES);
        try {
            JSONObject trade = new JSONObject();
            trade.put("symbol", symbol);
            trade.put("name", name == null ? symbol : name);
            trade.put("side", side);
            trade.put("qty", qty);
            trade.put("price", price);
            trade.put("at", System.currentTimeMillis());
            JSONArray next = new JSONArray();
            next.put(trade);
            int max = Math.min(trades.length(), 29);
            for (int i = 0; i < max; i++) next.put(trades.opt(i));
            p.edit().putString(KEY_TRADES, next.toString()).apply();
        } catch (Exception ignored) {
            // The trade itself is already saved.
        }
    }

    static void resetPaper(Context context) {
        SharedPreferences p = prefs(context);
        p.edit()
                .putString(KEY_CASH, String.valueOf(START_CASH))
                .putString(KEY_PAPER, "{}")
                .putString(KEY_TRADES, "[]")
                .apply();
    }

    // ---------- Real holdings ----------

    static JSONObject getHoldings(Context context) {
        return readObject(prefs(context), KEY_HOLDINGS);
    }

    static void saveHolding(Context context, String symbol, String name, double qty, double avgPrice) {
        SharedPreferences p = prefs(context);
        JSONObject holdings = readObject(p, KEY_HOLDINGS);
        try {
            JSONObject item = new JSONObject();
            item.put("symbol", symbol);
            item.put("name", name == null ? symbol : name);
            item.put("qty", qty);
            item.put("avgPrice", avgPrice);
            holdings.put(symbol, item);
            p.edit().putString(KEY_HOLDINGS, holdings.toString()).apply();
        } catch (Exception ignored) {
            // Nothing else to do. The next read will show the old data.
        }
    }

    static void removeHolding(Context context, String symbol) {
        SharedPreferences p = prefs(context);
        JSONObject holdings = readObject(p, KEY_HOLDINGS);
        holdings.remove(symbol);
        p.edit().putString(KEY_HOLDINGS, holdings.toString()).apply();
    }

    // ---------- Fingerprint lock ----------

    static boolean isLockEnabled(Context context) {
        return prefs(context).getBoolean(KEY_LOCK, false);
    }

    static void setLockEnabled(Context context, boolean enabled) {
        prefs(context).edit().putBoolean(KEY_LOCK, enabled).apply();
    }
}

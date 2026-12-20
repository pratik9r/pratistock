package in.stocksathi.app;

import android.annotation.SuppressLint;
import android.app.Activity;
import android.app.AlertDialog;
import android.content.ActivityNotFoundException;
import android.content.Context;
import android.content.Intent;
import android.content.res.ColorStateList;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.Drawable;
import android.graphics.drawable.GradientDrawable;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.os.SystemClock;
import android.text.Editable;
import android.text.InputType;
import android.text.TextUtils;
import android.text.TextWatcher;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.view.WindowManager;
import android.view.inputmethod.EditorInfo;
import android.view.inputmethod.InputMethodManager;
import android.webkit.JavascriptInterface;
import android.webkit.WebResourceRequest;
import android.webkit.WebResourceResponse;
import android.webkit.WebSettings;
import android.webkit.WebView;
import android.webkit.WebViewClient;
import android.widget.EditText;
import android.widget.FrameLayout;
import android.widget.HorizontalScrollView;
import android.widget.ImageButton;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ListView;
import android.widget.ProgressBar;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;

import org.json.JSONArray;
import org.json.JSONObject;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Iterator;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

public class MainActivity extends Activity {
    private static final String APP_HOST = "appassets.androidplatform.net";
    private static final String ENGINE_URL = "https://" + APP_HOST + "/engine.html";
    private static final String ASSET_ROOT = "www";
    private static final String USER_AGENT =
            "Mozilla/5.0 (Linux; Android 14; Mobile) AppleWebKit/537.36 (KHTML, like Gecko) "
                    + "Chrome/124.0.0.0 Mobile Safari/537.36";

    // The data engine may only ask the native layer to fetch these hosts.
    private static final Set<String> ALLOWED_HOSTS = new HashSet<>(Arrays.asList(
            "query1.finance.yahoo.com",
            "query2.finance.yahoo.com",
            "fc.yahoo.com",
            "finance.yahoo.com",
            "news.google.com",
            "economictimes.indiatimes.com",
            "www.livemint.com"
    ));

    private static final int CONNECT_TIMEOUT_MS = 15000;
    private static final int READ_TIMEOUT_MS = 20000;
    private static final int MAX_BODY_BYTES = 6 * 1024 * 1024;
    private static final long NEWS_POLL_MS = 60000L;

    private static final int TAB_COUNT = 5;
    private static final String[] TAB_SUBTITLES = {
            "Top 10 picks today", "200 stocks · Large, Midcap & Smallcap",
            "Paper trading at live prices", "Your real holdings and my take",
            "News, settings and how this works"
    };
    private static final String[] TAB_LABELS = {"Picks", "Stocks", "Paper", "My Stocks", "More"};
    private static final int[] TAB_ICONS = {
            R.drawable.ic_star, R.drawable.ic_list, R.drawable.ic_pie,
            R.drawable.ic_briefcase, R.drawable.ic_more
    };
    private static final String[] FILTER_KEYS = {"all", "strong", "watch", "avoid"};
    private static final String[] FILTER_LABELS = {"All", "Strong", "Watch", "Avoid"};
    private static final String[] CAP_KEYS = {"all", "large", "mid", "small"};
    private static final String[] CAP_LABELS = {"All 200", "Large 100", "Midcap 50", "Smallcap 50"};

    interface EngineCallback {
        void onResult(JSONObject result);
    }

    // Hidden WebView engine.
    private WebView engineView;
    private final ExecutorService pool = Executors.newFixedThreadPool(8);
    private boolean engineReady = false;
    private final List<Runnable> engineQueue = new ArrayList<>();
    private final Map<String, EngineCallback> engineCallbacks = new HashMap<>();
    private int engineRequestSeq = 0;

    // Activity state.
    private JSONObject data;
    private JSONObject marketNews;
    private JSONArray marketNewsItems;
    private boolean initialLoaded = false;
    private boolean stockLoading = false;
    private boolean newsLoading = false;
    private boolean resumed = false;
    private int currentTab = 0;
    private long lastNewsAttemptAt = 0L;
    private final Handler handler = new Handler(Looper.getMainLooper());
    private Runnable newsPollRunnable;
    private Runnable engineTimeoutRunnable;

    // Splash and fingerprint lock state.
    private SplashView splashView;
    private long splashShownAt = 0L;
    private boolean splashDismissed = false;
    private boolean splashDismissStarted = false;
    private LinearLayout lockView;
    private TextView lockMessageView;
    private boolean lockPromptRunning = false;
    private long pausedAt = 0L;

    // Views.
    private FrameLayout root;
    private FrameLayout contentRoot;
    private ScrollView picksScroll;
    private ScrollView newsScroll;
    private ScrollView aboutScroll;
    private PaperTab paperTab;
    private HoldingsTab holdingsTab;
    private MoreTab moreTab;
    private LinearLayout allTab;
    private LinearLayout bottomNav;
    private LinearLayout loadingView;
    private LinearLayout errorView;
    private TextView errorMessageView;
    private LinearLayout picksParent;
    private LinearLayout noticeContainer;
    private LinearLayout pulseContainer;
    private LinearLayout newsScrollParent;

    private TextView subtitleView;
    private ImageButton refreshBtn;
    private ProgressBar refreshProgress;

    private LinearLayout[] navItems = new LinearLayout[TAB_COUNT];
    private ImageView[] navIcons = new ImageView[TAB_COUNT];
    private TextView[] navLabels = new TextView[TAB_COUNT];

    private EditText allSearch;
    private ListView allList;
    private StockAdapter adapter;
    private TextView allCount;
    private TextView allEmpty;
    private TextView[] filterChips = new TextView[4];
    private TextView[] capChips = new TextView[4];
    private String verdictFilter = "all";
    private String capFilter = "all";

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        getWindow().setStatusBarColor(UiKit.BG);
        buildUi();
        setupEngine();

        engineTimeoutRunnable = () -> {
            if (!engineReady) {
                stockLoading = false;
                newsLoading = false;
                updateRefreshUi();
                hideSplashThen(() -> showError(true,
                        "The data engine did not start. Please close and open the app again."));
            }
        };
        handler.postDelayed(engineTimeoutRunnable, 15000);

        loadStocks(false);
    }

    // ---------------------------------------------------------------------
    // Native UI
    // ---------------------------------------------------------------------

    private void buildUi() {
        root = new FrameLayout(this);
        root.setBackgroundColor(UiKit.BG);
        root.setLayoutParams(new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));

        LinearLayout main = UiKit.vertical(this);
        main.setBackgroundColor(UiKit.BG);
        main.addView(buildAppBar(), UiKit.lp(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));

        contentRoot = new FrameLayout(this);
        contentRoot.setLayoutParams(UiKit.lpWeight(
                ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f));
        buildTabViews();

        loadingView = buildLoadingView();
        loadingView.setVisibility(View.GONE);
        errorView = buildErrorView();
        errorView.setVisibility(View.GONE);
        contentRoot.addView(loadingView, frameParams());
        contentRoot.addView(errorView, frameParams());

        main.addView(contentRoot);
        bottomNav = buildBottomNav();
        bottomNav.setVisibility(View.GONE);
        main.addView(bottomNav, UiKit.lp(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));

        root.addView(main, new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));

        // Lock screen sits above the app. The splash sits above everything while loading.
        lockView = buildLockView();
        lockView.setVisibility(View.GONE);
        root.addView(lockView, frameParams());

        splashView = new SplashView(this);
        splashView.setProgress(2, "Starting secure engine…");
        splashShownAt = SystemClock.uptimeMillis();
        root.addView(splashView, frameParams());
        setContentView(root);
    }

    private FrameLayout.LayoutParams frameParams() {
        return new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT);
    }

    private LinearLayout buildAppBar() {
        LinearLayout wrapper = UiKit.vertical(this);
        wrapper.setBackgroundColor(UiKit.BG);

        LinearLayout bar = UiKit.horizontal(this);
        bar.setBackgroundColor(UiKit.BG);
        bar.setMinimumHeight(UiKit.dp(this, 62));
        bar.setPadding(UiKit.dp(this, 14), UiKit.dp(this, 10), UiKit.dp(this, 8), UiKit.dp(this, 10));

        TextView logo = UiKit.display(this, "P", 19, Color.WHITE);
        logo.setGravity(Gravity.CENTER);
        logo.setBackground(UiKit.gradientBg(new int[]{0xFF4F46E5, 0xFF7C3AED, 0xFF22D3EE}, this, 13));
        logo.setElevation(UiKit.dp(this, 3));
        logo.setLayoutParams(UiKit.lp(UiKit.dp(this, 38), UiKit.dp(this, 38)));
        bar.addView(logo);

        LinearLayout titles = UiKit.vertical(this);
        LinearLayout.LayoutParams titlesParams = UiKit.lpWeight(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
        titlesParams.leftMargin = UiKit.dp(this, 11);
        titles.setLayoutParams(titlesParams);
        TextView brand = UiKit.display(this, "PratiStock", 20, UiKit.INK);
        brand.setLetterSpacing(0.01f);
        titles.addView(brand);
        subtitleView = UiKit.tv(this, TAB_SUBTITLES[0], 11, UiKit.MUTED, Typeface.NORMAL);
        LinearLayout.LayoutParams subParams = UiKit.lp(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        subParams.topMargin = UiKit.dp(this, 2);
        subtitleView.setLayoutParams(subParams);
        titles.addView(subtitleView);
        bar.addView(titles);

        refreshProgress = new ProgressBar(this, null, android.R.attr.progressBarStyleSmall);
        refreshProgress.setIndeterminate(true);
        refreshProgress.setIndeterminateTintList(ColorStateList.valueOf(Color.WHITE));
        refreshProgress.setVisibility(View.GONE);
        LinearLayout.LayoutParams progressParams = UiKit.lp(UiKit.dp(this, 24), UiKit.dp(this, 24));
        progressParams.rightMargin = UiKit.dp(this, 4);
        refreshProgress.setLayoutParams(progressParams);
        bar.addView(refreshProgress);

        refreshBtn = new ImageButton(this);
        refreshBtn.setImageResource(R.drawable.ic_refresh);
        refreshBtn.setColorFilter(Color.WHITE);
        refreshBtn.setScaleType(ImageView.ScaleType.FIT_CENTER);
        refreshBtn.setPadding(UiKit.dp(this, 9), UiKit.dp(this, 9), UiKit.dp(this, 9), UiKit.dp(this, 9));
        UiKit.pressable(refreshBtn, UiKit.circleBg(Color.TRANSPARENT, this), 0x40FFFFFF);
        refreshBtn.setLayoutParams(UiKit.lp(UiKit.dp(this, 42), UiKit.dp(this, 42)));
        refreshBtn.setContentDescription("Refresh prices, scores and news");
        refreshBtn.setOnClickListener(v -> onRefreshClicked());
        bar.addView(refreshBtn);
        wrapper.addView(bar);
        wrapper.addView(UiKit.divider(this));
        return wrapper;
    }

    private void buildTabViews() {
        // 0: Top Picks.
        picksScroll = new ScrollView(this);
        picksScroll.setBackgroundColor(UiKit.BG);
        picksScroll.setFillViewport(true);
        picksParent = UiKit.vertical(this);
        picksParent.setPadding(0, 0, 0, UiKit.dp(this, 18));
        picksScroll.addView(picksParent, new ScrollView.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        picksScroll.setVisibility(View.GONE);
        contentRoot.addView(picksScroll, frameParams());

        // 1: All stocks.
        allTab = buildAllTab();
        allTab.setVisibility(View.GONE);
        contentRoot.addView(allTab, frameParams());

        // 2: Paper trading.
        paperTab = new PaperTab(this);
        paperTab.getView().setVisibility(View.GONE);
        contentRoot.addView(paperTab.getView(), frameParams());

        // 3: My real holdings.
        holdingsTab = new HoldingsTab(this);
        holdingsTab.getView().setVisibility(View.GONE);
        contentRoot.addView(holdingsTab.getView(), frameParams());

        // 4: More (settings, news, about).
        moreTab = new MoreTab(this);
        moreTab.getView().setVisibility(View.GONE);
        moreTab.setHost(new MoreTab.Host() {
            @Override
            public boolean isLockOn() {
                return PortfolioStore.isLockEnabled(MainActivity.this);
            }

            @Override
            public void onLockToggleRequested(boolean wanted) {
                handleLockToggle(wanted);
            }
        });
        moreTab.setLockChecked(PortfolioStore.isLockEnabled(this));
        moreTab.renderMarketNews(null, null);
        contentRoot.addView(moreTab.getView(), frameParams());
    }

    private LinearLayout buildBottomNav() {
        LinearLayout nav = UiKit.vertical(this);
        nav.setBackgroundColor(UiKit.CARD);
        nav.setElevation(UiKit.dp(this, 10));
        View line = new View(this);
        line.setBackgroundColor(UiKit.LINE);
        nav.addView(line, UiKit.lp(ViewGroup.LayoutParams.MATCH_PARENT, Math.max(1, UiKit.dp(this, 1))));

        LinearLayout row = UiKit.horizontal(this);
        row.setPadding(UiKit.dp(this, 4), 0, UiKit.dp(this, 4), 0);
        row.setLayoutParams(UiKit.lp(ViewGroup.LayoutParams.MATCH_PARENT, UiKit.dp(this, 66)));
        for (int i = 0; i < TAB_COUNT; i++) {
            final int index = i;
            LinearLayout item = UiKit.vertical(this);
            item.setGravity(Gravity.CENTER_HORIZONTAL);
            item.setPadding(UiKit.dp(this, 2), UiKit.dp(this, 9), UiKit.dp(this, 2), UiKit.dp(this, 6));
            item.setLayoutParams(UiKit.lpWeight(0, ViewGroup.LayoutParams.MATCH_PARENT, 1f));
            UiKit.pressable(item, UiKit.roundBg(Color.TRANSPARENT, this, 0), 0x22FFFFFF);
            item.setOnClickListener(v -> selectTab(index));

            ImageView icon = UiKit.iconView(this, TAB_ICONS[i], 23, UiKit.MUTED);
            TextView label = UiKit.medium(this, TAB_LABELS[i], 9.5f, UiKit.MUTED);
            LinearLayout.LayoutParams labelParams = UiKit.lp(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            labelParams.topMargin = UiKit.dp(this, 3);
            label.setLayoutParams(labelParams);

            item.addView(icon);
            item.addView(label);
            row.addView(item);
            navItems[i] = item;
            navIcons[i] = icon;
            navLabels[i] = label;
        }
        nav.addView(row);
        return nav;
    }

    private LinearLayout buildLoadingView() {
        LinearLayout view = UiKit.vertical(this);
        view.setGravity(Gravity.CENTER);
        view.setBackgroundColor(UiKit.BG);
        view.setClickable(true);
        view.setPadding(UiKit.dp(this, 32), UiKit.dp(this, 32), UiKit.dp(this, 32), UiKit.dp(this, 32));

        TextView logo = UiKit.display(this, "P", 34, Color.WHITE);
        logo.setGravity(Gravity.CENTER);
        logo.setBackground(UiKit.gradientBg(new int[]{0xFF4F46E5, 0xFF7C3AED, 0xFF22D3EE}, this, 24));
        logo.setLayoutParams(UiKit.lp(UiKit.dp(this, 78), UiKit.dp(this, 78)));
        view.addView(logo);

        TextView title = UiKit.bold(this, "PratiStock", 24, UiKit.INK);
        title.setGravity(Gravity.CENTER);
        LinearLayout.LayoutParams titleParams = UiKit.lp(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        titleParams.topMargin = UiKit.dp(this, 18);
        title.setLayoutParams(titleParams);
        view.addView(title);

        TextView sub = UiKit.tv(this, "Checking 100 stocks, analyst views and news…", 13, UiKit.MUTED, Typeface.NORMAL);
        sub.setGravity(Gravity.CENTER);
        LinearLayout.LayoutParams subParams = UiKit.lp(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        subParams.topMargin = UiKit.dp(this, 7);
        sub.setLayoutParams(subParams);
        view.addView(sub);

        ProgressBar bar = new ProgressBar(this, null, android.R.attr.progressBarStyleHorizontal);
        bar.setIndeterminate(true);
        bar.setIndeterminateTintList(ColorStateList.valueOf(UiKit.BRAND));
        LinearLayout.LayoutParams barParams = UiKit.lp(UiKit.dp(this, 210), ViewGroup.LayoutParams.WRAP_CONTENT);
        barParams.topMargin = UiKit.dp(this, 24);
        bar.setLayoutParams(barParams);
        view.addView(bar);

        TextView note = UiKit.tv(this, "First load takes a few seconds. Prices are saved for 10 minutes.",
                11, UiKit.MUTED, Typeface.NORMAL);
        note.setGravity(Gravity.CENTER);
        LinearLayout.LayoutParams noteParams = UiKit.lp(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        noteParams.topMargin = UiKit.dp(this, 14);
        note.setLayoutParams(noteParams);
        view.addView(note);
        return view;
    }

    private LinearLayout buildErrorView() {
        LinearLayout view = UiKit.vertical(this);
        view.setGravity(Gravity.CENTER);
        view.setBackgroundColor(UiKit.BG);
        view.setClickable(true);
        view.setPadding(UiKit.dp(this, 32), UiKit.dp(this, 32), UiKit.dp(this, 32), UiKit.dp(this, 32));

        TextView icon = UiKit.bold(this, "!", 28, UiKit.BAD);
        icon.setGravity(Gravity.CENTER);
        icon.setBackground(UiKit.circleBg(UiKit.SOFT_BAD, this));
        icon.setLayoutParams(UiKit.lp(UiKit.dp(this, 70), UiKit.dp(this, 70)));
        view.addView(icon);

        TextView title = UiKit.bold(this, "Could not load stocks", 20, UiKit.INK);
        title.setGravity(Gravity.CENTER);
        LinearLayout.LayoutParams titleParams = UiKit.lp(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        titleParams.topMargin = UiKit.dp(this, 16);
        title.setLayoutParams(titleParams);
        view.addView(title);

        errorMessageView = UiKit.tv(this,
                "Check your internet connection, then try again.", 13, UiKit.MUTED, Typeface.NORMAL);
        errorMessageView.setGravity(Gravity.CENTER);
        errorMessageView.setLineSpacing(0f, 1.15f);
        LinearLayout.LayoutParams msgParams = UiKit.lp(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        msgParams.topMargin = UiKit.dp(this, 8);
        msgParams.leftMargin = UiKit.dp(this, 8);
        msgParams.rightMargin = UiKit.dp(this, 8);
        errorMessageView.setLayoutParams(msgParams);
        view.addView(errorMessageView);

        TextView retry = UiKit.button(this, "Try again", UiKit.BRAND, Color.WHITE);
        LinearLayout.LayoutParams retryParams = UiKit.lp(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        retryParams.topMargin = UiKit.dp(this, 22);
        retry.setLayoutParams(retryParams);
        retry.setOnClickListener(v -> {
            if (stockLoading) return;
            showError(false, "");
            showLoading(true);
            loadStocks(true);
        });
        view.addView(retry);
        return view;
    }

    private LinearLayout buildAllTab() {
        LinearLayout tab = UiKit.vertical(this);
        tab.setBackgroundColor(UiKit.BG);
        tab.setPadding(0, UiKit.dp(this, 12), 0, 0);

        allSearch = new EditText(this);
        allSearch.setHint("Search stocks, sectors, symbols");
        allSearch.setSingleLine(true);
        allSearch.setImeOptions(EditorInfo.IME_ACTION_SEARCH);
        allSearch.setInputType(InputType.TYPE_CLASS_TEXT);
        allSearch.setTextSize(TypedValue.COMPLEX_UNIT_SP, 14);
        allSearch.setTextColor(UiKit.INK);
        allSearch.setHintTextColor(UiKit.MUTED);
        allSearch.setTypeface(Typeface.create("sans-serif", Typeface.NORMAL));
        allSearch.setBackground(UiKit.strokeBg(UiKit.CARD, UiKit.LINE, this, 16, 1));
        allSearch.setCompoundDrawablesWithIntrinsicBounds(R.drawable.ic_search, 0, 0, 0);
        allSearch.setCompoundDrawablePadding(UiKit.dp(this, 9));
        allSearch.setCompoundDrawableTintList(ColorStateList.valueOf(UiKit.MUTED));
        allSearch.setPadding(UiKit.dp(this, 14), 0, UiKit.dp(this, 14), 0);
        allSearch.setGravity(Gravity.CENTER_VERTICAL);
        LinearLayout.LayoutParams searchParams = UiKit.lp(ViewGroup.LayoutParams.MATCH_PARENT, UiKit.dp(this, 47));
        searchParams.leftMargin = UiKit.dp(this, 14);
        searchParams.rightMargin = UiKit.dp(this, 14);
        allSearch.setLayoutParams(searchParams);
        allSearch.addTextChangedListener(new TextWatcher() {
            @Override public void beforeTextChanged(CharSequence s, int start, int count, int after) {}
            @Override public void onTextChanged(CharSequence s, int start, int before, int count) {}
            @Override public void afterTextChanged(Editable s) { applyFilters(); }
        });
        tab.addView(allSearch);

        // Market-cap segments: All 200, Large 100, Midcap 50, Smallcap 50.
        HorizontalScrollView capScroll = new HorizontalScrollView(this);
        capScroll.setHorizontalScrollBarEnabled(false);
        LinearLayout.LayoutParams capScrollParams = UiKit.lp(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        capScrollParams.leftMargin = UiKit.dp(this, 14);
        capScrollParams.rightMargin = UiKit.dp(this, 14);
        capScrollParams.topMargin = UiKit.dp(this, 12);
        capScroll.setLayoutParams(capScrollParams);
        LinearLayout capRow = UiKit.horizontal(this);
        for (int i = 0; i < 4; i++) {
            final String key = CAP_KEYS[i];
            TextView chip = UiKit.medium(this, CAP_LABELS[i], 12, UiKit.INK);
            chip.setGravity(Gravity.CENTER);
            LinearLayout.LayoutParams chipParams = UiKit.lp(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            chipParams.rightMargin = UiKit.dp(this, 8);
            chip.setLayoutParams(chipParams);
            int padH = UiKit.dp(this, 15);
            int padV = UiKit.dp(this, 8);
            chip.setPadding(padH, padV, padH, padV);
            chip.setOnClickListener(v -> setCapFilter(key));
            capRow.addView(chip);
            capChips[i] = chip;
        }
        capScroll.addView(capRow);
        tab.addView(capScroll);
        updateCapStyles();

        HorizontalScrollView chipScroll = new HorizontalScrollView(this);
        chipScroll.setHorizontalScrollBarEnabled(false);
        LinearLayout.LayoutParams chipScrollParams = UiKit.lp(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        chipScrollParams.leftMargin = UiKit.dp(this, 14);
        chipScrollParams.rightMargin = UiKit.dp(this, 14);
        chipScrollParams.topMargin = UiKit.dp(this, 9);
        chipScroll.setLayoutParams(chipScrollParams);
        LinearLayout chips = UiKit.horizontal(this);
        for (int i = 0; i < 4; i++) {
            final String key = FILTER_KEYS[i];
            TextView chip = UiKit.medium(this, FILTER_LABELS[i], 12, UiKit.INK);
            chip.setGravity(Gravity.CENTER);
            LinearLayout.LayoutParams chipParams = UiKit.lp(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            chipParams.rightMargin = UiKit.dp(this, 8);
            chip.setLayoutParams(chipParams);
            int padH = UiKit.dp(this, 15);
            int padV = UiKit.dp(this, 7);
            chip.setPadding(padH, padV, padH, padV);
            chip.setOnClickListener(v -> setVerdictFilter(key));
            chips.addView(chip);
            filterChips[i] = chip;
        }
        chipScroll.addView(chips);
        tab.addView(chipScroll);
        updateChipStyles();

        allCount = UiKit.tv(this, "Loading stocks…", 12, UiKit.MUTED, Typeface.NORMAL);
        LinearLayout.LayoutParams countParams = UiKit.lp(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        countParams.leftMargin = UiKit.dp(this, 16);
        countParams.rightMargin = UiKit.dp(this, 16);
        countParams.topMargin = UiKit.dp(this, 12);
        countParams.bottomMargin = UiKit.dp(this, 6);
        allCount.setLayoutParams(countParams);
        tab.addView(allCount);

        FrameLayout listBox = new FrameLayout(this);
        LinearLayout.LayoutParams boxParams = UiKit.lpWeight(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f);
        boxParams.leftMargin = UiKit.dp(this, 14);
        boxParams.rightMargin = UiKit.dp(this, 14);
        boxParams.bottomMargin = UiKit.dp(this, 12);
        listBox.setLayoutParams(boxParams);

        allList = new ListView(this);
        allList.setDivider(new android.graphics.drawable.ColorDrawable(UiKit.LINE));
        allList.setDividerHeight(Math.max(1, UiKit.dp(this, 1)));
        allList.setBackground(UiKit.strokeBg(UiKit.CARD, UiKit.LINE, this, 20, 1));
        allList.setClipToOutline(true);
        allList.setCacheColorHint(Color.TRANSPARENT);
        allList.setSelector(UiKit.selectableItemBg(this));
        allList.setVerticalScrollBarEnabled(false);
        allList.setPadding(0, UiKit.dp(this, 4), 0, UiKit.dp(this, 4));
        allList.setClipToPadding(false);
        allList.setOnItemClickListener((parent, view, position, id) -> {
            if (adapter != null && position >= 0 && position < adapter.getCount()) {
                openDetail(adapter.getItem(position));
            }
        });
        listBox.addView(allList, new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));

        allEmpty = UiKit.tv(this, "No stocks match your search.", 13, UiKit.MUTED, Typeface.NORMAL);
        allEmpty.setGravity(Gravity.CENTER);
        FrameLayout.LayoutParams emptyParams = new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        emptyParams.gravity = Gravity.CENTER;
        emptyParams.leftMargin = UiKit.dp(this, 20);
        emptyParams.rightMargin = UiKit.dp(this, 20);
        allEmpty.setLayoutParams(emptyParams);
        allEmpty.setVisibility(View.GONE);
        listBox.addView(allEmpty);

        tab.addView(listBox);
        return tab;
    }

    private void updateChipStyles() {
        for (int i = 0; i < filterChips.length; i++) {
            TextView chip = filterChips[i];
            if (chip == null) continue;
            boolean selected = FILTER_KEYS[i].equals(verdictFilter);
            int textColor = selected ? Color.WHITE : UiKit.INK;
            int bgColor = selected ? UiKit.BRAND : UiKit.CARD_ALT;
            chip.setTextColor(textColor);
            chip.setBackground(UiKit.roundBg(bgColor, this, 1000));
        }
    }

    private void updateCapStyles() {
        for (int i = 0; i < capChips.length; i++) {
            TextView chip = capChips[i];
            if (chip == null) continue;
            boolean selected = CAP_KEYS[i].equals(capFilter);
            int textColor = selected ? 0xFF06251C : UiKit.INK;
            int bgColor = selected ? UiKit.ACCENT : UiKit.CARD_ALT;
            chip.setTextColor(textColor);
            chip.setBackground(UiKit.roundBg(bgColor, this, 1000));
        }
    }

    private void setVerdictFilter(String key) {
        verdictFilter = key;
        updateChipStyles();
        applyFilters();
    }

    private void setCapFilter(String key) {
        capFilter = key;
        updateCapStyles();
        applyFilters();
    }

    private void applyFilters() {
        if (adapter == null || allSearch == null) return;
        String query = allSearch.getText().toString();
        adapter.setFilter(query, verdictFilter, capFilter);
        int shown = adapter.getCount();
        boolean empty = shown == 0;
        allEmpty.setVisibility(empty ? View.VISIBLE : View.GONE);
        allList.setVisibility(empty ? View.INVISIBLE : View.VISIBLE);

        JSONObject summary = data == null ? null : data.optJSONObject("summary");
        boolean noQuery = query.trim().isEmpty();
        if (noQuery && "all".equals(verdictFilter) && summary != null) {
            if ("all".equals(capFilter)) {
                allCount.setText(summary.optInt("total") + " stocks · "
                        + summary.optInt("strong") + " strong · "
                        + summary.optInt("watch") + " watch · "
                        + summary.optInt("avoid") + " avoid");
            } else {
                String title = "mid".equals(capFilter) ? "Midcap Top 50" : "small".equals(capFilter)
                        ? "Smallcap Top 50" : "Largecap Top 100";
                int total = 0;
                JSONArray stocks = data == null ? null : data.optJSONArray("stocks");
                if (stocks != null) {
                    for (int i = 0; i < stocks.length(); i++) {
                        JSONObject stock = stocks.optJSONObject(i);
                        if (stock != null && capFilter.equals(stock.optString("cap", "large"))) total++;
                    }
                }
                allCount.setText(title + " · " + total + " stocks · ranked by score");
            }
        } else {
            int total = summary == null ? shown : summary.optInt("total", shown);
            allCount.setText("Showing " + shown + " of " + total + " stocks");
        }
    }

    // ---------------------------------------------------------------------
    // Dashboard rendering
    // ---------------------------------------------------------------------

    private void renderAll() {
        if (data == null) return;
        renderPicks();
        JSONArray stocks = data.optJSONArray("stocks");
        adapter = new StockAdapter(this, stocks, this::openDetail);
        allList.setAdapter(adapter);
        applyFilters();
        if (paperTab != null) paperTab.render(stocks, this::openDetail);
        if (holdingsTab != null) holdingsTab.render(stocks, this::openDetail);
        if (moreTab != null) {
            moreTab.setHost(new MoreTab.Host() {
                @Override
                public boolean isLockOn() {
                    return PortfolioStore.isLockEnabled(MainActivity.this);
                }

                @Override
                public void onLockToggleRequested(boolean wanted) {
                    handleLockToggle(wanted);
                }
            });
            moreTab.renderMarketNews(marketNews, marketNewsItems);
        }
    }

    private void renderPicks() {
        if (picksParent == null || data == null) return;
        picksParent.removeAllViews();

        addFull(picksParent, buildHeroCard(), 14, 12, 14, 0);

        noticeContainer = UiKit.vertical(this);
        picksParent.addView(noticeContainer, UiKit.lp(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        updateNotice();

        pulseContainer = UiKit.vertical(this);
        picksParent.addView(pulseContainer, UiKit.lp(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        renderPulse();

        LinearLayout smart = buildSmartMoneyCard();
        if (smart != null) {
            addFull(picksParent, smart, 14, 12, 14, 0);
        }

        LinearLayout header = UiKit.vertical(this);
        header.addView(UiKit.bold(this, "Top 10 to consider", 20, UiKit.INK));
        TextView sub = UiKit.tv(this, "Top scores across 200 large, midcap and smallcap stocks.", 12, UiKit.MUTED, Typeface.NORMAL);
        LinearLayout.LayoutParams subParams = UiKit.lp(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        subParams.topMargin = UiKit.dp(this, 3);
        sub.setLayoutParams(subParams);
        header.addView(sub);
        addFull(picksParent, header, 16, 18, 16, 8);

        JSONArray stocks = data.optJSONArray("stocks");
        if (stocks != null) {
            int count = Math.min(10, stocks.length());
            for (int i = 0; i < count; i++) {
                JSONObject stock = stocks.optJSONObject(i);
                if (stock == null) continue;
                addFull(picksParent, buildStockCard(stock), 14, 0, 14, 12);
            }
        }

        TextView footer = UiKit.tv(this, "Information only. Not financial advice.", 11, UiKit.MUTED, Typeface.NORMAL);
        footer.setGravity(Gravity.CENTER);
        addFull(picksParent, footer, 16, 6, 16, 18);
    }

    private void addFull(LinearLayout parent, View child, int left, int top, int right, int bottom) {
        LinearLayout.LayoutParams params = UiKit.lp(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        params.setMargins(UiKit.dp(this, left), UiKit.dp(this, top),
                UiKit.dp(this, right), UiKit.dp(this, bottom));
        child.setLayoutParams(params);
        parent.addView(child);
    }

    private LinearLayout buildHeroCard() {
        JSONObject summary = data.optJSONObject("summary");
        if (summary == null) summary = new JSONObject();

        GradientDrawable gradient = new GradientDrawable(
                GradientDrawable.Orientation.TL_BR,
                new int[]{0xFF1E1B4B, 0xFF4338CA, 0xFF7C3AED, 0xFF0EA5E9});
        gradient.setCornerRadius(UiKit.dp(this, 26));

        LinearLayout card = UiKit.vertical(this);
        card.setBackground(gradient);
        card.setElevation(UiKit.dp(this, 5));
        card.setPadding(UiKit.dp(this, 18), UiKit.dp(this, 18), UiKit.dp(this, 18), UiKit.dp(this, 17));

        TextView eyebrow = UiKit.medium(this, "PRATISTOCK · DAILY INSTITUTIONAL CHECK", 10, 0xD9FFFFFF);
        eyebrow.setLetterSpacing(0.12f);
        card.addView(eyebrow);

        TextView title = UiKit.display(this, "Where is smart money likely to look today?", 23, Color.WHITE);
        title.setLineSpacing(0f, 1.02f);
        LinearLayout.LayoutParams titleParams = UiKit.lp(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        titleParams.topMargin = UiKit.dp(this, 8);
        title.setLayoutParams(titleParams);
        card.addView(title);

        int total = summary.optInt("total", 0);
        int strong = summary.optInt("strong", 0);
        int average = summary.optInt("averageScore", 0);
        String leading = total > 0
                ? "Five checks on " + total + " NSE stocks across large, midcap and smallcap, plus analyst views, institutional holding and fresh news."
                : "Five checks on NSE stocks, plus analyst views, institutional holding and fresh news.";
        TextView sub = UiKit.tv(this, leading, 12, 0xFFE0E7FF, Typeface.NORMAL);
        sub.setLineSpacing(0f, 1.14f);
        LinearLayout.LayoutParams subParams = UiKit.lp(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        subParams.topMargin = UiKit.dp(this, 7);
        sub.setLayoutParams(subParams);
        card.addView(sub);

        LinearLayout stats = UiKit.horizontal(this);
        stats.setGravity(Gravity.TOP);
        LinearLayout.LayoutParams statsParams = UiKit.lp(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        statsParams.topMargin = UiKit.dp(this, 16);
        stats.setLayoutParams(statsParams);
        addHeroStat(stats, String.valueOf(total), "STOCKS");
        addHeroStat(stats, String.valueOf(strong), "LOOK STRONG");
        addHeroStat(stats, String.valueOf(average), "AVG SCORE");
        card.addView(stats);

        LinearLayout chips = UiKit.horizontal(this);
        LinearLayout.LayoutParams chipsParams = UiKit.lp(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        chipsParams.topMargin = UiKit.dp(this, 15);
        chips.setLayoutParams(chipsParams);

        JSONObject benchmark = data.optJSONObject("benchmark");
        String benchText = "Nifty 50 data not available";
        if (benchmark != null && !benchmark.isNull("return6m")) {
            double r = benchmark.optDouble("return6m", Double.NaN);
            if (Double.isFinite(r)) {
                String arrow = r >= 0 ? "▲" : "▼";
                benchText = "Nifty 50 6M  " + arrow + " " + String.format(Locale.US, "%.1f%%", Math.abs(r));
            }
        }
        chips.addView(heroChip(benchText));
        chips.addView(UiKit.hSpacer(this, 8));
        chips.addView(heroChip("As of " + UiKit.fmtDate(data.optString("dataAsOf", ""))));
        card.addView(chips);

        String detail = data.optBoolean("marketClosed", false)
                ? "Market closed · last traded prices" : "Latest available prices";
        detail += " · Last checked " + UiKit.fmtDateTime(data.optString("fetchedAt", ""));
        TextView stamp = UiKit.tv(this, detail, 10.5f, 0xCCFFFFFF, Typeface.NORMAL);
        LinearLayout.LayoutParams stampParams = UiKit.lp(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        stampParams.topMargin = UiKit.dp(this, 10);
        stamp.setLayoutParams(stampParams);
        card.addView(stamp);
        return card;
    }

    private void addHeroStat(LinearLayout row, String value, String label) {
        LinearLayout col = UiKit.vertical(this);
        col.setLayoutParams(UiKit.lpWeight(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        col.addView(UiKit.bold(this, value, 24, Color.WHITE));
        TextView labelView = UiKit.medium(this, label, 9.5f, 0xFFC7D2FE);
        labelView.setLetterSpacing(0.06f);
        LinearLayout.LayoutParams labelParams = UiKit.lp(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        labelParams.topMargin = UiKit.dp(this, 2);
        labelView.setLayoutParams(labelParams);
        col.addView(labelView);
        row.addView(col);
    }

    private TextView heroChip(String text) {
        TextView chip = UiKit.medium(this, text, 10.5f, Color.WHITE);
        chip.setBackground(UiKit.roundBg(0x33FFFFFF, this, 1000));
        chip.setPadding(UiKit.dp(this, 10), UiKit.dp(this, 6), UiKit.dp(this, 10), UiKit.dp(this, 6));
        return chip;
    }

    private void updateNotice() {
        if (noticeContainer == null || data == null) return;
        noticeContainer.removeAllViews();
        String warning = data.isNull("warning") ? "" : data.optString("warning", "");
        boolean fallback = "stale-fallback".equals(data.optString("cacheStatus", "")) || !warning.isEmpty();
        boolean stale = data.optBoolean("stale", false) || fallback;
        if (!stale) return;

        String message;
        if (fallback) {
            String lead = warning.isEmpty()
                    ? "Fresh data could not be fetched right now. These are the last saved prices."
                    : warning;
            message = lead + " Prices are from " + UiKit.fmtDateTime(data.optString("dataAsOf", "")) + ".";
        } else {
            message = "These prices are from " + UiKit.fmtDateTime(data.optString("dataAsOf", ""))
                    + " and may be out of date. Tap Refresh to try again.";
        }
        TextView banner = UiKit.tv(this, message, 12, 0xFFFDE68A, Typeface.NORMAL);
        banner.setBackground(UiKit.strokeBg(UiKit.SOFT_WARN, 0x55FBBF24, this, 14, 1));
        banner.setPadding(UiKit.dp(this, 12), UiKit.dp(this, 10), UiKit.dp(this, 12), UiKit.dp(this, 10));
        banner.setLineSpacing(0f, 1.14f);
        addFull(noticeContainer, banner, 14, 10, 14, 0);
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

    private void renderPulse() {
        if (pulseContainer == null) return;
        pulseContainer.removeAllViews();
        addFull(pulseContainer, buildPulseCard(), 14, 12, 14, 0);
    }

    private LinearLayout buildPulseCard() {
        LinearLayout card = UiKit.card(this);

        LinearLayout head = UiKit.horizontal(this);
        TextView title = UiKit.bold(this, "Market pulse", 16, UiKit.INK);
        title.setLayoutParams(UiKit.lpWeight(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        head.addView(title);
        head.addView(UiKit.pill(this, "● Fast news", UiKit.GOOD, UiKit.SOFT_GOOD, 10.5f));
        card.addView(head);

        TextView sub = UiKit.tv(this, "Fast headlines from the market. Updates every 60 seconds.",
                11.5f, UiKit.MUTED, Typeface.NORMAL);
        LinearLayout.LayoutParams subParams = UiKit.lp(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        subParams.topMargin = UiKit.dp(this, 4);
        sub.setLayoutParams(subParams);
        card.addView(sub);

        TextView updated = UiKit.tv(this, newsUpdatedText(marketNews), 11, UiKit.MUTED, Typeface.NORMAL);
        LinearLayout.LayoutParams updParams = UiKit.lp(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        updParams.topMargin = UiKit.dp(this, 6);
        updated.setLayoutParams(updParams);
        card.addView(updated);

        JSONArray items = marketNewsItems;
        if (items == null || items.length() == 0) {
            TextView empty = UiKit.tv(this, "No market headlines available right now.",
                    12, UiKit.MUTED, Typeface.NORMAL);
            LinearLayout.LayoutParams emptyParams = UiKit.lp(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            emptyParams.topMargin = UiKit.dp(this, 10);
            empty.setLayoutParams(emptyParams);
            card.addView(empty);
        } else {
            int count = Math.min(4, items.length());
            for (int i = 0; i < count; i++) {
                JSONObject item = items.optJSONObject(i);
                if (item == null) continue;
                LinearLayout row = buildNewsRow(item);
                LinearLayout.LayoutParams rowParams = (LinearLayout.LayoutParams) row.getLayoutParams();
                rowParams.topMargin = UiKit.dp(this, 11);
                row.setLayoutParams(rowParams);
                card.addView(row);
            }
        }

        TextView allNews = UiKit.medium(this, "All news and market view  ›", 12, UiKit.ACCENT);
        allNews.setBackground(UiKit.selectableItemBg(this));
        allNews.setPadding(UiKit.dp(this, 8), UiKit.dp(this, 8), UiKit.dp(this, 8), UiKit.dp(this, 4));
        LinearLayout.LayoutParams allParams = UiKit.lp(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        allParams.topMargin = UiKit.dp(this, 6);
        allParams.leftMargin = -UiKit.dp(this, 4);
        allNews.setLayoutParams(allParams);
        allNews.setOnClickListener(v -> selectTab(4));
        card.addView(allNews);
        return card;
    }

    private LinearLayout buildNewsRow(JSONObject item) {
        LinearLayout row = UiKit.horizontal(this);
        row.setGravity(Gravity.TOP);
        row.setLayoutParams(UiKit.lp(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));

        String tone = item.optString("tone", "neutral");
        View dot = new View(this);
        dot.setBackground(UiKit.circleBg(UiKit.toneColor(tone), this));
        LinearLayout.LayoutParams dotParams = UiKit.lp(UiKit.dp(this, 8), UiKit.dp(this, 8));
        dotParams.topMargin = UiKit.dp(this, 4);
        dotParams.rightMargin = UiKit.dp(this, 10);
        dot.setLayoutParams(dotParams);

        LinearLayout body = UiKit.vertical(this);
        body.setLayoutParams(UiKit.lpWeight(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));

        TextView title = UiKit.medium(this, item.optString("title", "Headline"), 13, UiKit.INK);
        title.setLineSpacing(0f, 1.12f);
        final String link = item.optString("link", "");
        if (link.startsWith("http://") || link.startsWith("https://")) {
            title.setOnClickListener(v -> UiKit.openUrl(this, link));
        }
        body.addView(title);

        String meta = item.optString("source", "News");
        String relative = UiKit.fmtRelative(item.optString("publishedAt", ""));
        if (!relative.isEmpty()) meta += " · " + relative;
        TextView metaView = UiKit.tv(this, meta, 11, UiKit.MUTED, Typeface.NORMAL);
        LinearLayout.LayoutParams metaParams = UiKit.lp(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        metaParams.topMargin = UiKit.dp(this, 3);
        metaView.setLayoutParams(metaParams);
        body.addView(metaView);

        row.addView(dot);
        row.addView(body);
        return row;
    }

    private LinearLayout buildStockCard(JSONObject stock) {
        LinearLayout card = UiKit.card(this);
        String verdict = stock.optString("verdict", "watch");
        int score = stock.optInt("score", 0);

        LinearLayout head = UiKit.horizontal(this);
        head.setGravity(Gravity.CENTER_VERTICAL);

        TextView rank = UiKit.pill(this, "#" + stock.optInt("rank", 0), UiKit.BRAND, UiKit.SOFT_GOOD, 11);
        head.addView(rank);

        LinearLayout idBlock = UiKit.vertical(this);
        LinearLayout.LayoutParams idParams = UiKit.lpWeight(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
        idParams.leftMargin = UiKit.dp(this, 10);
        idParams.rightMargin = UiKit.dp(this, 8);
        idBlock.setLayoutParams(idParams);
        TextView name = UiKit.bold(this, stock.optString("name", "Stock"), 17, UiKit.INK);
        name.setMaxLines(2);
        idBlock.addView(name);
        String meta = stock.optString("ticker", "") + " · " + UiKit.capLabel(stock.optString("cap", "large"))
                + " · " + stock.optString("sector", "");
        TextView metaView = UiKit.tv(this, meta, 11.5f, UiKit.MUTED, Typeface.NORMAL);
        metaView.setSingleLine(true);
        metaView.setEllipsize(TextUtils.TruncateAt.END);
        LinearLayout.LayoutParams metaParams = UiKit.lp(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        metaParams.topMargin = UiKit.dp(this, 3);
        metaView.setLayoutParams(metaParams);
        idBlock.addView(metaView);
        head.addView(idBlock);

        ScoreRingView ring = new ScoreRingView(this);
        ring.setLayoutParams(UiKit.lp(UiKit.dp(this, 60), UiKit.dp(this, 60)));
        ring.setScore(score, verdict);
        head.addView(ring);
        card.addView(head);

        LinearLayout quote = UiKit.horizontal(this);
        LinearLayout.LayoutParams quoteParams = UiKit.lp(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        quoteParams.topMargin = UiKit.dp(this, 12);
        quote.setLayoutParams(quoteParams);
        quote.addView(UiKit.pill(this, "● " + stock.optString("verdictLabel", "Watch it"),
                UiKit.verdictColor(verdict), UiKit.verdictSoft(verdict), 11.5f));
        View filler = new View(this);
        filler.setLayoutParams(UiKit.lpWeight(0, 1, 1f));
        quote.addView(filler);

        LinearLayout priceBlock = UiKit.vertical(this);
        priceBlock.setGravity(Gravity.END);
        priceBlock.setLayoutParams(UiKit.lp(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        TextView price = UiKit.display(this, UiKit.fmtPrice(stock.optDouble("price", Double.NaN)), 19, UiKit.INK);
        price.setGravity(Gravity.END);
        priceBlock.addView(price);
        TextView change = buildChangeView(stock);
        LinearLayout.LayoutParams changeParams = UiKit.lp(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        changeParams.topMargin = UiKit.dp(this, 2);
        change.setLayoutParams(changeParams);
        priceBlock.addView(change);
        quote.addView(priceBlock);
        card.addView(quote);

        UiKit.addSignals(this, card, stock.optJSONArray("signals"));

        TextView analystStrip = UiKit.medium(this, analystSummary(stock), 11.5f, UiKit.INK);
        analystStrip.setBackground(UiKit.roundBg(UiKit.SOFT_BG, this, 12));
        analystStrip.setPadding(UiKit.dp(this, 11), UiKit.dp(this, 9), UiKit.dp(this, 11), UiKit.dp(this, 9));
        analystStrip.setLineSpacing(0f, 1.14f);
        LinearLayout.LayoutParams stripParams = UiKit.lp(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        stripParams.topMargin = UiKit.dp(this, 12);
        analystStrip.setLayoutParams(stripParams);
        card.addView(analystStrip);

        LinearLayout newsBox = UiKit.vertical(this);
        LinearLayout.LayoutParams newsBoxParams = UiKit.lp(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        newsBoxParams.topMargin = UiKit.dp(this, 12);
        newsBox.setLayoutParams(newsBoxParams);

        LinearLayout newsHead = UiKit.horizontal(this);
        TextView newsTitle = UiKit.medium(this, "In the news", 12, UiKit.INK);
        newsTitle.setLayoutParams(UiKit.lpWeight(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        newsHead.addView(newsTitle);
        JSONObject news = stock.optJSONObject("news");
        String tone = news == null ? "none" : news.optString("tone", "neutral");
        String toneLabel = news == null || news.isNull("toneLabel")
                ? "No fresh news" : news.optString("toneLabel", "No fresh news");
        newsHead.addView(UiKit.pill(this, toneLabel, UiKit.toneColor(tone), UiKit.toneSoft(tone), 10));
        newsBox.addView(newsHead);

        JSONArray headlines = news == null ? null : news.optJSONArray("headlines");
        if (headlines == null || headlines.length() == 0) {
            TextView noNews = UiKit.tv(this, "No fresh company headlines in the last 14 days.",
                    12, UiKit.MUTED, Typeface.NORMAL);
            LinearLayout.LayoutParams noParams = UiKit.lp(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            noParams.topMargin = UiKit.dp(this, 7);
            noNews.setLayoutParams(noParams);
            newsBox.addView(noNews);
        } else {
            int shown = Math.min(2, headlines.length());
            for (int i = 0; i < shown; i++) {
                JSONObject item = headlines.optJSONObject(i);
                if (item == null) continue;
                TextView title = UiKit.tv(this, item.optString("title", "Headline"), 12, UiKit.INK, Typeface.NORMAL);
                final String link = item.optString("link", "");
                if (link.startsWith("http://") || link.startsWith("https://")) {
                    title.setOnClickListener(v -> UiKit.openUrl(this, link));
                }
                LinearLayout.LayoutParams titleParams = UiKit.lp(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
                titleParams.topMargin = UiKit.dp(this, 7);
                title.setLayoutParams(titleParams);
                newsBox.addView(title);

                String metaText = item.optString("source", "News");
                String relative = UiKit.fmtRelative(item.optString("publishedAt", ""));
                if (!relative.isEmpty()) metaText += " · " + relative;
                TextView headMeta = UiKit.tv(this, metaText, 10.5f, UiKit.MUTED, Typeface.NORMAL);
                LinearLayout.LayoutParams hmParams = UiKit.lp(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
                hmParams.topMargin = UiKit.dp(this, 2);
                headMeta.setLayoutParams(hmParams);
                newsBox.addView(headMeta);
            }
        }
        card.addView(newsBox);

        LinearLayout footer = UiKit.horizontal(this);
        footer.setBackground(UiKit.selectableItemBg(this));
        footer.setPadding(UiKit.dp(this, 6), UiKit.dp(this, 10), UiKit.dp(this, 6), UiKit.dp(this, 4));
        LinearLayout.LayoutParams footerParams = UiKit.lp(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        footerParams.topMargin = UiKit.dp(this, 6);
        footer.setLayoutParams(footerParams);
        footer.setClickable(true);
        TextView footerText = UiKit.medium(this, "Open institutional view and full details", 12.5f, UiKit.ACCENT);
        footerText.setLayoutParams(UiKit.lpWeight(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        footer.addView(footerText);
        footer.addView(UiKit.iconView(this, R.drawable.ic_chevron, 16, UiKit.ACCENT));
        footer.setOnClickListener(v -> openDetail(stock));
        card.addView(footer);

        return card;
    }

    private TextView buildChangeView(JSONObject stock) {
        double pct = stock.optDouble("changePercent", 0);
        double change = stock.optDouble("change", 0);
        String arrow = pct > 0.0001 ? "▲" : pct < -0.0001 ? "▼" : "•";
        int color = pct > 0.0001 ? UiKit.GOOD : pct < -0.0001 ? UiKit.BAD : UiKit.MUTED;
        String pctText = (pct > 0 ? "+" : "") + String.format(Locale.US, "%.2f%%", pct);
        String text = arrow + " " + UiKit.fmtChange(change) + " (" + pctText + ") today";
        TextView view = UiKit.medium(this, text, 11.5f, color);
        view.setGravity(Gravity.END);
        return view;
    }

    private String analystSummary(JSONObject stock) {
        JSONObject analyst = stock.optJSONObject("analyst");
        if (analyst == null) return "Analyst rating not available for this stock.";
        String label = analyst.isNull("ratingLabel") ? "" : analyst.optString("ratingLabel", "");
        int count = analyst.optInt("analysts", 0);
        if (label.isEmpty() || count < 1) {
            return "Analyst rating not available for this stock.";
        }
        StringBuilder builder = new StringBuilder("Analysts: ");
        builder.append(label).append(" · ").append(count).append(count == 1 ? " analyst" : " analysts");
        double target = analyst.optDouble("targetMean", Double.NaN);
        double upside = analyst.optDouble("upsidePct", Double.NaN);
        if (Double.isFinite(target)) {
            builder.append(" · Target ").append(UiKit.fmtTarget(target));
            if (Double.isFinite(upside)) {
                builder.append(" (").append(UiKit.fmtSignedPct(upside)).append(")");
            }
        }
        return builder.toString();
    }

    private void renderNewsTab() {
        if (newsScrollParent == null) return;
        newsScrollParent.removeAllViews();

        LinearLayout head = UiKit.horizontal(this);
        TextView title = UiKit.bold(this, "Market pulse", 22, UiKit.INK);
        title.setLayoutParams(UiKit.lpWeight(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        head.addView(title);
        head.addView(UiKit.pill(this, "● Fast news", UiKit.GOOD, UiKit.SOFT_GOOD, 10.5f));
        newsScrollParent.addView(head);

        TextView sub = UiKit.tv(this, "Fast headlines from the market. Updates every 60 seconds.",
                12, UiKit.MUTED, Typeface.NORMAL);
        LinearLayout.LayoutParams subParams = UiKit.lp(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        subParams.topMargin = UiKit.dp(this, 5);
        sub.setLayoutParams(subParams);
        newsScrollParent.addView(sub);

        TextView updated = UiKit.tv(this, newsUpdatedText(marketNews), 11.5f, UiKit.MUTED, Typeface.NORMAL);
        LinearLayout.LayoutParams updParams = UiKit.lp(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        updParams.topMargin = UiKit.dp(this, 8);
        updated.setLayoutParams(updParams);
        newsScrollParent.addView(updated);

        String sources = newsSourcesText(marketNews);
        if (!sources.isEmpty()) {
            TextView sourceView = UiKit.tv(this, sources, 11, UiKit.MUTED, Typeface.NORMAL);
            LinearLayout.LayoutParams srcParams = UiKit.lp(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            srcParams.topMargin = UiKit.dp(this, 3);
            sourceView.setLayoutParams(srcParams);
            newsScrollParent.addView(sourceView);
        }

        String warning = newsWarning(marketNews);
        if (!warning.isEmpty()) {
            TextView banner = UiKit.tv(this, warning, 12, 0xFFFDE68A, Typeface.NORMAL);
            banner.setBackground(UiKit.strokeBg(UiKit.SOFT_WARN, 0x55FBBF24, this, 14, 1));
            banner.setPadding(UiKit.dp(this, 12), UiKit.dp(this, 10), UiKit.dp(this, 12), UiKit.dp(this, 10));
            banner.setLineSpacing(0f, 1.14f);
            addFull(newsScrollParent, banner, 0, 10, 0, 0);
        }

        LinearLayout card = UiKit.card(this);
        LinearLayout.LayoutParams cardParams = UiKit.lp(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        cardParams.topMargin = UiKit.dp(this, 12);
        card.setLayoutParams(cardParams);

        JSONArray items = marketNewsItems;
        if (items == null || items.length() == 0) {
            TextView emptyTitle = UiKit.medium(this, "No market headlines right now.", 14, UiKit.INK);
            card.addView(emptyTitle);
            TextView emptySub = UiKit.tv(this, "Check your internet connection and tap Refresh to try again.",
                    12, UiKit.MUTED, Typeface.NORMAL);
            LinearLayout.LayoutParams emptyParams = UiKit.lp(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            emptyParams.topMargin = UiKit.dp(this, 6);
            emptySub.setLayoutParams(emptyParams);
            card.addView(emptySub);
        } else {
            int count = Math.min(30, items.length());
            for (int i = 0; i < count; i++) {
                JSONObject item = items.optJSONObject(i);
                if (item == null) continue;
                if (i > 0) {
                    View divider = UiKit.divider(this);
                    LinearLayout.LayoutParams divParams = UiKit.lp(
                            ViewGroup.LayoutParams.MATCH_PARENT, Math.max(1, UiKit.dp(this, 1)));
                    divParams.topMargin = UiKit.dp(this, 12);
                    divider.setLayoutParams(divParams);
                    card.addView(divider);
                }
                LinearLayout row = buildNewsRow(item);
                LinearLayout.LayoutParams rowParams = (LinearLayout.LayoutParams) row.getLayoutParams();
                rowParams.topMargin = i == 0 ? 0 : UiKit.dp(this, 12);
                row.setLayoutParams(rowParams);
                card.addView(row);
            }
        }
        newsScrollParent.addView(card);

        TextView note = UiKit.tv(this,
                "News tone is a simple keyword count on headlines, not a full reading of each article. "
                        + "Market headlines come from Economic Times, Mint and Google News RSS.",
                11, UiKit.MUTED, Typeface.NORMAL);
        note.setLineSpacing(0f, 1.18f);
        LinearLayout.LayoutParams noteParams = UiKit.lp(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        noteParams.topMargin = UiKit.dp(this, 12);
        note.setLayoutParams(noteParams);
        newsScrollParent.addView(note);
    }

    // ---------------------------------------------------------------------
    // About tab
    // ---------------------------------------------------------------------

    private void buildAboutContent(LinearLayout parent) {
        LinearLayout intro = UiKit.card(this);
        TextView eyebrow = UiKit.medium(this, "HOW THIS WORKS", 10, UiKit.BRAND);
        eyebrow.setLetterSpacing(0.12f);
        intro.addView(eyebrow);
        TextView title = UiKit.bold(this, "Five simple tests. One score out of 100.", 21, UiKit.INK);
        title.setLineSpacing(0f, 1.05f);
        LinearLayout.LayoutParams titleParams = UiKit.lp(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        titleParams.topMargin = UiKit.dp(this, 8);
        title.setLayoutParams(titleParams);
        intro.addView(title);
        TextView p = UiKit.tv(this,
                "Each test gives up to 20 points. The higher the total, the more the signals line up in the stock's favour today.",
                12.5f, UiKit.MUTED, Typeface.NORMAL);
        p.setLineSpacing(0f, 1.2f);
        LinearLayout.LayoutParams pParams = UiKit.lp(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        pParams.topMargin = UiKit.dp(this, 8);
        p.setLayoutParams(pParams);
        intro.addView(p);
        parent.addView(intro);

        // The five checks.
        LinearLayout methods = UiKit.card(this);
        LinearLayout.LayoutParams methodsParams = UiKit.lp(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        methodsParams.topMargin = UiKit.dp(this, 12);
        methods.setLayoutParams(methodsParams);
        methods.addView(UiKit.bold(this, "The five checks", 16, UiKit.INK));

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
                View divider = UiKit.divider(this);
                LinearLayout.LayoutParams divParams = UiKit.lp(
                        ViewGroup.LayoutParams.MATCH_PARENT, Math.max(1, UiKit.dp(this, 1)));
                divParams.topMargin = UiKit.dp(this, 12);
                divParams.bottomMargin = UiKit.dp(this, 12);
                divider.setLayoutParams(divParams);
                methods.addView(divider);
            }
            LinearLayout top = UiKit.horizontal(this);
            LinearLayout.LayoutParams topParams = UiKit.lp(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            topParams.topMargin = i == 0 ? UiKit.dp(this, 12) : 0;
            top.setLayoutParams(topParams);
            TextView num = UiKit.bold(this, String.valueOf(i + 1), 13, UiKit.BRAND);
            num.setGravity(Gravity.CENTER);
            num.setBackground(UiKit.circleBg(UiKit.SOFT_GOOD, this));
            num.setLayoutParams(UiKit.lp(UiKit.dp(this, 28), UiKit.dp(this, 28)));
            top.addView(num);
            TextView name = UiKit.medium(this, methodTitles[i], 14, UiKit.INK);
            LinearLayout.LayoutParams nameParams = UiKit.lpWeight(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
            nameParams.leftMargin = UiKit.dp(this, 9);
            name.setLayoutParams(nameParams);
            top.addView(name);
            top.addView(UiKit.pill(this, "20 pts", UiKit.BRAND, UiKit.SOFT_GOOD, 10));
            methods.addView(top);

            TextView desc = UiKit.tv(this, methodTexts[i], 12, UiKit.MUTED, Typeface.NORMAL);
            desc.setLineSpacing(0f, 1.18f);
            LinearLayout.LayoutParams descParams = UiKit.lp(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            descParams.topMargin = UiKit.dp(this, 7);
            desc.setLayoutParams(descParams);
            methods.addView(desc);
        }
        parent.addView(methods);

        // Score guide.
        LinearLayout guide = UiKit.card(this);
        LinearLayout.LayoutParams guideParams = UiKit.lp(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        guideParams.topMargin = UiKit.dp(this, 12);
        guide.setLayoutParams(guideParams);
        guide.addView(UiKit.bold(this, "Score guide", 16, UiKit.INK));
        guide.addView(guideRow("70–100", "Looks strong", UiKit.GOOD, UiKit.SOFT_GOOD));
        guide.addView(guideRow("45–69", "Watch it", UiKit.WARN, UiKit.SOFT_WARN));
        guide.addView(guideRow("0–44", "Avoid", UiKit.BAD, UiKit.SOFT_BAD));
        TextView guideNote = UiKit.tv(this,
                "A high score means the five signals look good today. It does not mean the stock is cheap, or that its price cannot fall. Scores compare stocks with each other.",
                11.5f, UiKit.MUTED, Typeface.NORMAL);
        guideNote.setLineSpacing(0f, 1.18f);
        LinearLayout.LayoutParams noteParams = UiKit.lp(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        noteParams.topMargin = UiKit.dp(this, 10);
        guideNote.setLayoutParams(noteParams);
        guide.addView(guideNote);
        parent.addView(guide);

        // Sources.
        LinearLayout sources = UiKit.card(this);
        LinearLayout.LayoutParams srcParams = UiKit.lp(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        srcParams.topMargin = UiKit.dp(this, 12);
        sources.setLayoutParams(srcParams);
        sources.addView(UiKit.bold(this, "Where the numbers come from", 16, UiKit.INK));
        TextView srcText = UiKit.tv(this,
                "Prices and quarterly or annual results come from Yahoo Finance public data. Analyst ratings also come from Yahoo Finance. Company news comes from Google News RSS. Market headlines come from Economic Times, Mint and Google News RSS. Scores are cached for 10 minutes. Fast news updates every 60 seconds, and Refresh checks everything again. Free data can be delayed or wrong.",
                12, UiKit.MUTED, Typeface.NORMAL);
        srcText.setLineSpacing(0f, 1.18f);
        LinearLayout.LayoutParams srcTextParams = UiKit.lp(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        srcTextParams.topMargin = UiKit.dp(this, 8);
        srcText.setLayoutParams(srcTextParams);
        sources.addView(srcText);
        parent.addView(sources);

        // Disclaimer.
        LinearLayout disclaimer = UiKit.vertical(this);
        disclaimer.setBackground(UiKit.strokeBg(UiKit.SOFT_WARN, 0x55FBBF24, this, 18, 1));
        disclaimer.setPadding(UiKit.dp(this, 16), UiKit.dp(this, 16), UiKit.dp(this, 16), UiKit.dp(this, 16));
        LinearLayout.LayoutParams disParams = UiKit.lp(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        disParams.topMargin = UiKit.dp(this, 12);
        disclaimer.setLayoutParams(disParams);
        disclaimer.addView(UiKit.bold(this, "This is an information tool, not financial advice.", 14, 0xFFFDE68A));
        TextView disText = UiKit.tv(this,
                "PratiStock only ranks stocks from public data. Analyst views are the average of analysts who cover the company, and they can be wrong. News tone is a simple keyword check on headlines. The app does not know your goals, taxes or risk. It does not connect to a broker and cannot place real orders. Check prices on NSE or BSE, and talk to a registered financial adviser before you invest.",
                12, 0xFFFDE68A, Typeface.NORMAL);
        disText.setLineSpacing(0f, 1.18f);
        LinearLayout.LayoutParams disTextParams = UiKit.lp(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        disTextParams.topMargin = UiKit.dp(this, 7);
        disText.setLayoutParams(disTextParams);
        disclaimer.addView(disText);
        parent.addView(disclaimer);

        TextView footer = UiKit.tv(this, "PratiStock 3.0 · Built for Pratik · Information only",
                11, UiKit.MUTED, Typeface.NORMAL);
        footer.setGravity(Gravity.CENTER);
        LinearLayout.LayoutParams footerParams = UiKit.lp(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        footerParams.topMargin = UiKit.dp(this, 16);
        footer.setLayoutParams(footerParams);
        parent.addView(footer);
    }

    private LinearLayout guideRow(String range, String label, int color, int softColor) {
        LinearLayout row = UiKit.horizontal(this);
        LinearLayout.LayoutParams params = UiKit.lp(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        params.topMargin = UiKit.dp(this, 10);
        row.setLayoutParams(params);
        View dot = new View(this);
        dot.setBackground(UiKit.circleBg(color, this));
        LinearLayout.LayoutParams dotParams = UiKit.lp(UiKit.dp(this, 10), UiKit.dp(this, 10));
        dotParams.rightMargin = UiKit.dp(this, 9);
        dot.setLayoutParams(dotParams);
        row.addView(dot);
        TextView rangeView = UiKit.bold(this, range, 13, UiKit.INK);
        row.addView(rangeView);
        TextView labelView = UiKit.medium(this, "  " + label, 13, color);
        row.addView(labelView);
        return row;
    }

    // ---------------------------------------------------------------------
    // Institutional radar on the Picks tab
    // ---------------------------------------------------------------------

    private LinearLayout buildSmartMoneyCard() {
        JSONArray stocks = data == null ? null : data.optJSONArray("stocks");
        if (stocks == null) return null;

        List<JSONObject> picks = new ArrayList<>();
        for (int i = 0; i < stocks.length(); i++) {
            JSONObject stock = stocks.optJSONObject(i);
            if (stock == null || !"strong".equals(stock.optString("verdict", ""))) continue;
            JSONObject holdings = stock.optJSONObject("holdings");
            JSONObject metrics = stock.optJSONObject("metrics");
            double inst = holdings == null ? Double.NaN : holdings.optDouble("institutionsPct", Double.NaN);
            double vs200 = metrics == null ? Double.NaN : metrics.optDouble("priceVs200Pct", Double.NaN);
            boolean trendOk = !Double.isFinite(vs200) || vs200 > 0;
            if (Double.isFinite(inst) && inst >= 12 && trendOk) picks.add(stock);
        }
        // Sort by score, then by institutional holding.
        for (int i = 0; i < picks.size(); i++) {
            for (int j = i + 1; j < picks.size(); j++) {
                JSONObject a = picks.get(i);
                JSONObject b = picks.get(j);
                double aInst = a.optJSONObject("holdings") == null ? 0 : a.optJSONObject("holdings").optDouble("institutionsPct", 0);
                double bInst = b.optJSONObject("holdings") == null ? 0 : b.optJSONObject("holdings").optDouble("institutionsPct", 0);
                boolean swap = b.optInt("score", 0) > a.optInt("score", 0)
                        || (b.optInt("score", 0) == a.optInt("score", 0) && bInst > aInst);
                if (swap) {
                    picks.set(i, b);
                    picks.set(j, a);
                }
            }
        }
        boolean ownershipBased = picks.size() >= 2;
        if (!ownershipBased) {
            picks.clear();
            for (int i = 0; i < stocks.length() && picks.size() < 3; i++) {
                JSONObject stock = stocks.optJSONObject(i);
                if (stock != null && "strong".equals(stock.optString("verdict", ""))) picks.add(stock);
            }
        }
        if (picks.isEmpty()) return null;

        LinearLayout card = UiKit.card(this);
        TextView eyebrow = UiKit.medium(this, "INSTITUTIONAL RADAR", 10, UiKit.ACCENT);
        eyebrow.setLetterSpacing(0.14f);
        card.addView(eyebrow);
        TextView title = UiKit.bold(this, "Where large holders have a supportive setup", 16.5f, UiKit.INK);
        title.setLineSpacing(0f, 1.08f);
        LinearLayout.LayoutParams titleParams = UiKit.lp(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        titleParams.topMargin = UiKit.dp(this, 6);
        title.setLayoutParams(titleParams);
        card.addView(title);
        TextView sub = UiKit.tv(this,
                ownershipBased
                        ? "Strong score + price above the 200-day average + meaningful institutional holding."
                        : "Top strong-scoring stocks today. Full ownership data is still loading.",
                11.5f, UiKit.MUTED, Typeface.NORMAL);
        sub.setLineSpacing(0f, 1.14f);
        LinearLayout.LayoutParams subParams = UiKit.lp(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        subParams.topMargin = UiKit.dp(this, 5);
        sub.setLayoutParams(subParams);
        card.addView(sub);

        int shown = Math.min(3, picks.size());
        for (int i = 0; i < shown; i++) {
            final JSONObject stock = picks.get(i);
            if (i > 0) {
                View divider = UiKit.divider(this);
                LinearLayout.LayoutParams divParams = UiKit.lp(ViewGroup.LayoutParams.MATCH_PARENT, Math.max(1, UiKit.dp(this, 1)));
                divParams.topMargin = UiKit.dp(this, 11);
                divParams.bottomMargin = UiKit.dp(this, 11);
                divider.setLayoutParams(divParams);
                card.addView(divider);
            }
            LinearLayout row = UiKit.horizontal(this);
            row.setBackground(UiKit.selectableItemBg(this));
            row.setPadding(UiKit.dp(this, 4), UiKit.dp(this, 9), UiKit.dp(this, 4), UiKit.dp(this, 9));
            LinearLayout.LayoutParams rowParams = UiKit.lp(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            rowParams.topMargin = i == 0 ? UiKit.dp(this, 8) : 0;
            row.setLayoutParams(rowParams);

            TextView badge = UiKit.bold(this, String.valueOf(i + 1), 12, 0xFF06251C);
            badge.setGravity(Gravity.CENTER);
            badge.setBackground(UiKit.circleBg(UiKit.ACCENT, this));
            badge.setLayoutParams(UiKit.lp(UiKit.dp(this, 26), UiKit.dp(this, 26)));
            row.addView(badge);

            LinearLayout body = UiKit.vertical(this);
            LinearLayout.LayoutParams bodyParams = UiKit.lpWeight(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
            bodyParams.leftMargin = UiKit.dp(this, 10);
            body.setLayoutParams(bodyParams);
            body.addView(UiKit.bold(this, stock.optString("name", "Stock"), 14.5f, UiKit.INK));
            JSONObject holdings = stock.optJSONObject("holdings");
            double inst = holdings == null ? Double.NaN : holdings.optDouble("institutionsPct", Double.NaN);
            StringBuilder meta = new StringBuilder();
            if (Double.isFinite(inst)) meta.append("Institutions ").append(String.format(Locale.US, "%.1f%%", inst)).append(" · ");
            meta.append("Score ").append(stock.optInt("score", 0));
            meta.append(" · ").append(UiKit.capLabel(stock.optString("cap", "large")));
            TextView metaView = UiKit.tv(this, meta.toString(), 11.5f, UiKit.MUTED, Typeface.NORMAL);
            LinearLayout.LayoutParams metaParams = UiKit.lp(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            metaParams.topMargin = UiKit.dp(this, 3);
            metaView.setLayoutParams(metaParams);
            body.addView(metaView);
            row.addView(body);
            row.addView(UiKit.iconView(this, R.drawable.ic_chevron, 16, UiKit.MUTED));
            row.setOnClickListener(v -> openDetail(stock));
            card.addView(row);
        }

        TextView note = UiKit.tv(this,
                "Based on latest reported ownership, price trend and analyst data. Not live fund flows.",
                10.5f, UiKit.MUTED, Typeface.NORMAL);
        LinearLayout.LayoutParams noteParams = UiKit.lp(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        noteParams.topMargin = UiKit.dp(this, 8);
        note.setLayoutParams(noteParams);
        card.addView(note);
        return card;
    }

    // ---------------------------------------------------------------------
    // Fingerprint lock overlay
    // ---------------------------------------------------------------------

    private LinearLayout buildLockView() {
        LinearLayout view = UiKit.vertical(this);
        view.setGravity(Gravity.CENTER_HORIZONTAL);
        view.setBackground(UiKit.gradientBg(UiKit.GRADIENT_SPLASH, this, 0));
        view.setClickable(true);
        view.setPadding(UiKit.dp(this, 28), UiKit.dp(this, 28), UiKit.dp(this, 28), UiKit.dp(this, 28));

        View topSpace = new View(this);
        view.addView(topSpace, UiKit.lpWeight(0, 0, 1f));

        FrameLayout mark = new FrameLayout(this);
        mark.setLayoutParams(UiKit.lp(UiKit.dp(this, 92), UiKit.dp(this, 92)));
        TextView logo = UiKit.display(this, "P", 38, Color.WHITE);
        logo.setGravity(Gravity.CENTER);
        logo.setBackground(UiKit.gradientBg(new int[]{0xFF4F46E5, 0xFF7C3AED, 0xFF22D3EE}, this, 28));
        FrameLayout.LayoutParams logoParams = new FrameLayout.LayoutParams(UiKit.dp(this, 76), UiKit.dp(this, 76));
        logoParams.gravity = Gravity.CENTER;
        mark.addView(logo, logoParams);
        view.addView(mark);

        TextView title = UiKit.display(this, "PratiStock is locked", 24, Color.WHITE);
        title.setGravity(Gravity.CENTER);
        LinearLayout.LayoutParams titleParams = UiKit.lp(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        titleParams.topMargin = UiKit.dp(this, 20);
        title.setLayoutParams(titleParams);
        view.addView(title);

        lockMessageView = UiKit.tv(this, "Use your fingerprint to see your stocks.", 13, UiKit.MUTED, Typeface.NORMAL);
        lockMessageView.setGravity(Gravity.CENTER);
        lockMessageView.setLineSpacing(0f, 1.15f);
        LinearLayout.LayoutParams msgParams = UiKit.lp(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        msgParams.topMargin = UiKit.dp(this, 10);
        msgParams.leftMargin = UiKit.dp(this, 10);
        msgParams.rightMargin = UiKit.dp(this, 10);
        lockMessageView.setLayoutParams(msgParams);
        view.addView(lockMessageView);

        TextView unlock = UiKit.bold(this, "Unlock with fingerprint", 14.5f, 0xFF1B1440);
        unlock.setGravity(Gravity.CENTER);
        UiKit.pressable(unlock, UiKit.roundBg(Color.WHITE, this, 1000), 0x33000000);
        unlock.setPadding(UiKit.dp(this, 28), UiKit.dp(this, 14), UiKit.dp(this, 28), UiKit.dp(this, 14));
        LinearLayout.LayoutParams unlockParams = UiKit.lp(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        unlockParams.topMargin = UiKit.dp(this, 24);
        unlock.setLayoutParams(unlockParams);
        unlock.setOnClickListener(v -> requestUnlock());
        view.addView(unlock);

        TextView turnOff = UiKit.medium(this, "Turn off lock and open", 12, UiKit.ACCENT);
        turnOff.setPadding(UiKit.dp(this, 12), UiKit.dp(this, 14), UiKit.dp(this, 12), UiKit.dp(this, 8));
        LinearLayout.LayoutParams offParams = UiKit.lp(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        offParams.topMargin = UiKit.dp(this, 6);
        turnOff.setLayoutParams(offParams);
        turnOff.setOnClickListener(v -> {
            AppLock.cancel();
            lockPromptRunning = false;
            PortfolioStore.setLockEnabled(this, false);
            if (moreTab != null) moreTab.setLockChecked(false);
            lockView.setVisibility(View.GONE);
            Toast.makeText(this, "Fingerprint lock is off.", Toast.LENGTH_SHORT).show();
        });
        view.addView(turnOff);

        View bottomSpace = new View(this);
        view.addView(bottomSpace, UiKit.lpWeight(0, 0, 1f));

        TextView foot = UiKit.tv(this, "Your holdings and paper trades stay on this phone.", 11, UiKit.MUTED, Typeface.NORMAL);
        foot.setGravity(Gravity.CENTER);
        view.addView(foot);
        return view;
    }

    private void showLock() {
        if (lockView == null) return;
        lockPromptRunning = false;
        lockMessageView.setTextColor(UiKit.MUTED);
        lockMessageView.setText("Use your fingerprint to see your stocks.");
        lockView.setVisibility(View.VISIBLE);
        lockView.bringToFront();
        requestUnlock();
    }

    private void requestUnlock() {
        if (lockPromptRunning) return;
        lockPromptRunning = true;
        AppLock.authenticate(this, new AppLock.Callback() {
            @Override
            public void onUnlocked() {
                lockPromptRunning = false;
                if (lockView != null) lockView.setVisibility(View.GONE);
            }

            @Override
            public void onFailed(String message, boolean biometricsMissing) {
                lockPromptRunning = false;
                if (lockView == null || lockView.getVisibility() != View.VISIBLE) return;
                lockMessageView.setTextColor(UiKit.WARN);
                lockMessageView.setText(biometricsMissing
                        ? message + " Turn off the lock below to open the app."
                        : message);
            }
        });
    }

    private void handleLockToggle(boolean wanted) {
        if (!wanted) {
            PortfolioStore.setLockEnabled(this, false);
            if (moreTab != null) moreTab.setLockChecked(false);
            Toast.makeText(this, "Fingerprint lock is off.", Toast.LENGTH_SHORT).show();
            return;
        }
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.P || !AppLock.hasBiometric(this)) {
            if (moreTab != null) moreTab.setLockChecked(false);
            new AlertDialog.Builder(this)
                    .setTitle("Fingerprint lock")
                    .setMessage("Fingerprint lock needs Android 9 or newer, and a saved fingerprint in your phone settings.")
                    .setPositiveButton("OK", null)
                    .show();
            return;
        }
        AppLock.authenticate(this, new AppLock.Callback() {
            @Override
            public void onUnlocked() {
                PortfolioStore.setLockEnabled(MainActivity.this, true);
                if (moreTab != null) moreTab.setLockChecked(true);
                Toast.makeText(MainActivity.this, "Fingerprint lock is on.", Toast.LENGTH_SHORT).show();
            }

            @Override
            public void onFailed(String message, boolean biometricsMissing) {
                if (moreTab != null) moreTab.setLockChecked(false);
                Toast.makeText(MainActivity.this, message, Toast.LENGTH_LONG).show();
            }
        });
    }

    // ---------------------------------------------------------------------
    // Tabs, loading and refresh state
    // ---------------------------------------------------------------------

    private void selectTab(int index) {
        if (!initialLoaded) return;
        boolean changed = index != currentTab;
        currentTab = index;
        if (index == 2 && paperTab != null && data != null) {
            paperTab.render(data.optJSONArray("stocks"), this::openDetail);
        }
        if (index == 3 && holdingsTab != null && data != null) {
            holdingsTab.render(data.optJSONArray("stocks"), this::openDetail);
        }
        View[] tabs = new View[]{
                picksScroll, allTab,
                paperTab == null ? null : paperTab.getView(),
                holdingsTab == null ? null : holdingsTab.getView(),
                moreTab == null ? null : moreTab.getView()
        };
        for (int i = 0; i < tabs.length; i++) {
            View view = tabs[i];
            if (view == null) continue;
            view.setVisibility(i == index ? View.VISIBLE : View.GONE);
            if (i == index && changed) UiKit.animateIn(view, 0);
        }

        for (int i = 0; i < TAB_COUNT; i++) {
            boolean selected = i == index;
            int tint = selected ? UiKit.ACCENT : UiKit.MUTED;
            navIcons[i].setColorFilter(tint);
            navLabels[i].setTextColor(tint);
            navIcons[i].animate().scaleX(selected ? 1.12f : 1f).scaleY(selected ? 1.12f : 1f)
                    .setDuration(180).start();
        }
        subtitleView.setText(TAB_SUBTITLES[index]);

        if (index == 1 && changed) {
            allSearch.clearFocus();
            InputMethodManager imm = (InputMethodManager) getSystemService(Context.INPUT_METHOD_SERVICE);
            if (imm != null) imm.hideSoftInputFromWindow(allSearch.getWindowToken(), 0);
        }
        if (index == 4 && engineReady && (marketNewsItems == null || marketNewsItems.length() == 0)) {
            loadNews(false);
        }
    }

    private void showLoading(boolean visible) {
        // The splash screen handles the first load. This screen is only used for retries.
        if (loadingView == null) return;
        if (!splashDismissed) {
            loadingView.setVisibility(View.GONE);
            return;
        }
        loadingView.setVisibility(visible ? View.VISIBLE : View.GONE);
        if (visible) loadingView.bringToFront();
    }

    private void showError(boolean visible, String message) {
        if (visible) {
            if (message != null && !message.isEmpty()) errorMessageView.setText(message);
            errorView.setVisibility(View.VISIBLE);
            errorView.bringToFront();
            bottomNav.setVisibility(View.GONE);
        } else {
            errorView.setVisibility(View.GONE);
        }
    }

    private void updateRefreshUi() {
        boolean busy = stockLoading;
        refreshBtn.setVisibility(busy ? View.INVISIBLE : View.VISIBLE);
        refreshProgress.setVisibility(busy ? View.VISIBLE : View.GONE);
        refreshBtn.setEnabled(!busy);
    }

    private void onRefreshClicked() {
        if (stockLoading) return;
        loadStocks(true);
        loadNews(true);
    }

    private void onStockError(String message) {
        updateRefreshUi();
        if (data != null) {
            String text = message == null || message.isEmpty()
                    ? "Could not refresh right now. Showing earlier data." : message;
            if (!text.endsWith("Showing earlier data.")) text += " Showing earlier data.";
            Toast.makeText(this, text, Toast.LENGTH_LONG).show();
            return;
        }
        initialLoaded = false;
        String shown = message == null || message.isEmpty()
                ? "Check your internet connection, then try again." : message;
        hideSplashThen(() -> showError(true, shown));
    }

    private void openDetail(JSONObject stock) {
        if (stock == null) return;
        Intent intent = new Intent(this, StockDetailActivity.class);
        intent.putExtra("stock", stock.toString());
        startActivity(intent);
    }

    @Override
    public void onBackPressed() {
        if (initialLoaded && currentTab != 0) {
            selectTab(0);
        } else {
            super.onBackPressed();
        }
    }

    @Override
    protected void onResume() {
        super.onResume();
        resumed = true;
        // Relock after the app stayed in the background for one minute.
        if (pausedAt > 0 && initialLoaded && splashDismissed
                && PortfolioStore.isLockEnabled(this)
                && System.currentTimeMillis() - pausedAt > 60000L
                && (lockView == null || lockView.getVisibility() != View.VISIBLE)) {
            showLock();
        }
        pausedAt = 0L;
        if (initialLoaded && engineReady && marketNews != null) {
            long fetched = parseTime(marketNews.optString("fetchedAt", ""));
            if (fetched == 0L || System.currentTimeMillis() - fetched > NEWS_POLL_MS) {
                loadNews(false);
            }
        }
        scheduleNewsPoll();
    }

    @Override
    protected void onPause() {
        resumed = false;
        pausedAt = System.currentTimeMillis();
        if (newsPollRunnable != null) handler.removeCallbacks(newsPollRunnable);
        super.onPause();
    }

    private void scheduleNewsPoll() {
        if (newsPollRunnable != null) handler.removeCallbacks(newsPollRunnable);
        newsPollRunnable = new Runnable() {
            @Override
            public void run() {
                if (resumed && engineReady && initialLoaded && !stockLoading && !newsLoading) {
                    loadNews(false);
                }
                handler.postDelayed(this, NEWS_POLL_MS);
            }
        };
        handler.postDelayed(newsPollRunnable, NEWS_POLL_MS);
    }

    private static long parseTime(String iso) {
        try {
            return Instant.parse(iso).toEpochMilli();
        } catch (Exception ignored) {
            return 0L;
        }
    }

    // ---------------------------------------------------------------------
    // Data loading through the hidden local engine
    // ---------------------------------------------------------------------

    private void loadStocks(boolean force) {
        if (stockLoading) return;
        stockLoading = true;
        updateRefreshUi();
        runEngine("dashboard", force, result -> {
            stockLoading = false;
            updateRefreshUi();
            if (result != null && result.optBoolean("ok", false)) {
                JSONObject payload = result.optJSONObject("data");
                if (payload != null) {
                    applyData(payload);
                } else {
                    onStockError("The stock data was empty.");
                }
            } else {
                String message = result == null ? "Could not load stock data."
                        : result.optString("error", "Could not load stock data.");
                onStockError(message);
            }
        });
    }

    private void applyData(JSONObject payload) {
        data = payload;
        if (!payload.isNull("marketNews")) {
            JSONObject news = payload.optJSONObject("marketNews");
            if (news != null) {
                marketNews = news;
                marketNewsItems = news.optJSONArray("items");
            }
        }
        initialLoaded = true;
        showLoading(false);
        showError(false, "");
        bottomNav.setVisibility(View.VISIBLE);
        renderAll();
        selectTab(currentTab);
        updateRefreshUi();
        scheduleNewsPoll();
        if (splashView != null && !splashDismissed) {
            splashView.setProgress(100, "All 200 stocks are ready");
            long elapsed = SystemClock.uptimeMillis() - splashShownAt;
            long wait = Math.max(0L, 950L - elapsed);
            handler.postDelayed(this::dismissSplash, wait);
        }
        if (marketNewsItems == null || marketNewsItems.length() == 0) {
            loadNews(false);
        }
    }

    private void dismissSplash() {
        if (splashDismissStarted) return;
        splashDismissStarted = true;
        hideSplashThen(null);
    }

    private void hideSplashThen(Runnable after) {
        if (splashView == null || splashDismissed) {
            splashDismissed = true;
            if (after != null) after.run();
            return;
        }
        splashDismissStarted = true;
        splashView.dismiss(() -> {
            splashDismissed = true;
            if (after != null) {
                after.run();
            } else if (PortfolioStore.isLockEnabled(this)) {
                showLock();
            }
        });
    }

    private void loadNews(boolean force) {
        if (newsLoading) return;
        newsLoading = true;
        lastNewsAttemptAt = System.currentTimeMillis();
        runEngine("news", force, result -> {
            newsLoading = false;
            if (result != null && result.optBoolean("ok", false)) {
                JSONObject news = result.optJSONObject("data");
                if (news != null) {
                    JSONArray items = news.optJSONArray("items");
                    if (items != null && items.length() > 0) {
                        marketNews = news;
                        marketNewsItems = items;
                        if (initialLoaded) {
                            renderPulse();
                            if (moreTab != null) moreTab.renderMarketNews(marketNews, marketNewsItems);
                        }
                    }
                }
            }
        });
    }

    private void runEngine(final String kind, final boolean force, final EngineCallback callback) {
        final String requestId = "e" + (++engineRequestSeq);
        Runnable task = () -> {
            if (engineView == null) {
                callback.onResult(null);
                return;
            }
            engineCallbacks.put(requestId, callback);
            String function = "dashboard".equals(kind)
                    ? "__stockSathiFetchDashboard" : "__stockSathiFetchNews";
            String expression = "window." + function + "('" + requestId + "', " + (force ? "true" : "false") + ")";
            engineView.evaluateJavascript(expression, null);
        };
        if (engineReady) {
            task.run();
        } else {
            engineQueue.add(task);
        }
    }

    private void flushEngineQueue() {
        List<Runnable> queued = new ArrayList<>(engineQueue);
        engineQueue.clear();
        for (Runnable task : queued) task.run();
    }

    // ---------------------------------------------------------------------
    // Hidden WebView engine and native network bridge
    // ---------------------------------------------------------------------

    @SuppressLint("SetJavaScriptEnabled")
    private void setupEngine() {
        engineView = new WebView(this);
        WebSettings settings = engineView.getSettings();
        settings.setJavaScriptEnabled(true);
        settings.setDomStorageEnabled(true);
        settings.setDatabaseEnabled(true);
        settings.setAllowFileAccess(false);
        settings.setAllowContentAccess(false);
        settings.setSupportMultipleWindows(false);
        settings.setJavaScriptCanOpenWindowsAutomatically(false);
        settings.setMixedContentMode(WebSettings.MIXED_CONTENT_NEVER_ALLOW);
        settings.setCacheMode(WebSettings.LOAD_DEFAULT);
        settings.setUserAgentString(USER_AGENT);
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            settings.setSafeBrowsingEnabled(true);
        }

        engineView.addJavascriptInterface(new NativeBridge(), "StockSathiNative");
        engineView.setWebViewClient(new WebViewClient() {
            @Override
            public WebResourceResponse shouldInterceptRequest(WebView view, WebResourceRequest request) {
                Uri uri = request.getUrl();
                if ("https".equals(uri.getScheme()) && APP_HOST.equals(uri.getHost())) {
                    return serveAsset(uri.getPath());
                }
                return super.shouldInterceptRequest(view, request);
            }

            @Override
            public boolean shouldOverrideUrlLoading(WebView view, WebResourceRequest request) {
                Uri uri = request.getUrl();
                if ("https".equals(uri.getScheme()) && APP_HOST.equals(uri.getHost())) {
                    return false;
                }
                openExternally(uri);
                return true;
            }
        });
        engineView.setBackgroundColor(Color.TRANSPARENT);
        // 1 px WebView placed under the native UI. It runs the scoring engine only.
        root.addView(engineView, 0, new FrameLayout.LayoutParams(1, 1));
        engineView.loadUrl(ENGINE_URL);
    }

    private void openExternally(Uri uri) {
        if (uri == null) return;
        String scheme = uri.getScheme();
        if (!"https".equals(scheme) && !"http".equals(scheme)) return;
        try {
            Intent intent = new Intent(Intent.ACTION_VIEW, uri);
            intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
            startActivity(intent);
        } catch (ActivityNotFoundException ignored) {
            // No browser installed. Leave the app where it is.
        }
    }

    private String mimeTypeFor(String name) {
        String lower = name.toLowerCase(Locale.ROOT);
        if (lower.endsWith(".html") || lower.endsWith(".htm")) return "text/html";
        if (lower.endsWith(".css")) return "text/css";
        if (lower.endsWith(".js") || lower.endsWith(".mjs")) return "text/javascript";
        if (lower.endsWith(".svg")) return "image/svg+xml";
        if (lower.endsWith(".json")) return "application/json";
        if (lower.endsWith(".png")) return "image/png";
        if (lower.endsWith(".ico")) return "image/x-icon";
        return "application/octet-stream";
    }

    private WebResourceResponse notFound() {
        return new WebResourceResponse("text/plain", "utf-8", 404, "Not Found",
                new HashMap<String, String>(), new java.io.ByteArrayInputStream(new byte[0]));
    }

    private WebResourceResponse serveAsset(String rawPath) {
        String path = rawPath == null ? "/" : rawPath;
        if (path.contains("..")) return notFound();
        while (path.startsWith("/")) path = path.substring(1);
        if (path.isEmpty() || path.endsWith("/")) path = path + "index.html";

        try {
            InputStream stream = getAssets().open(ASSET_ROOT + "/" + path);
            Map<String, String> headers = new HashMap<>();
            headers.put("Cache-Control", "no-cache");
            headers.put("X-Content-Type-Options", "nosniff");
            return new WebResourceResponse(mimeTypeFor(path), "utf-8", 200, "OK", headers, stream);
        } catch (IOException missing) {
            if (!path.contains(".")) {
                try {
                    InputStream stream = getAssets().open(ASSET_ROOT + "/index.html");
                    return new WebResourceResponse("text/html", "utf-8", 200, "OK",
                            new HashMap<String, String>(), stream);
                } catch (IOException ignored) {
                    return notFound();
                }
            }
            return notFound();
        }
    }

    private static String errorPayload(String message) {
        try {
            return new JSONObject().put("ok", false)
                    .put("error", message == null ? "Network request failed" : message)
                    .toString();
        } catch (Exception ignored) {
            return "{\"ok\":false,\"error\":\"Network request failed\"}";
        }
    }

    private void deliver(String requestId, String payload) {
        final String script = "window.__stockSathiNativeCallback("
                + JSONObject.quote(requestId) + "," + JSONObject.quote(payload) + ");";
        runOnUiThread(() -> {
            if (engineView != null) engineView.evaluateJavascript(script, null);
        });
    }

    private static String readBody(InputStream stream) throws IOException {
        if (stream == null) return "";
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        byte[] buffer = new byte[8192];
        int total = 0;
        int read;
        while ((read = stream.read(buffer)) != -1) {
            total += read;
            if (total > MAX_BODY_BYTES) break;
            out.write(buffer, 0, read);
        }
        stream.close();
        return new String(out.toByteArray(), StandardCharsets.UTF_8);
    }

    private static void applyHeaders(HttpURLConnection connection, String headersJson) {
        connection.setRequestProperty("User-Agent", USER_AGENT);
        connection.setRequestProperty("Accept", "*/*");
        connection.setRequestProperty("Accept-Language", "en-IN,en;q=0.9");
        connection.setRequestProperty("Accept-Encoding", "identity");
        if (headersJson == null || headersJson.isEmpty()) return;
        try {
            JSONObject headers = new JSONObject(headersJson);
            Iterator<String> keys = headers.keys();
            while (keys.hasNext()) {
                String key = keys.next();
                String value = headers.optString(key, "");
                if ("Cookie".equalsIgnoreCase(key) || "Accept".equalsIgnoreCase(key)) {
                    connection.setRequestProperty(key, value);
                }
            }
        } catch (Exception ignored) {
            // Bad header JSON is ignored. The request still uses safe default headers.
        }
    }

    private String httpRequest(String urlText, String headersJson) throws Exception {
        URL url = new URL(urlText);
        if (!"https".equalsIgnoreCase(url.getProtocol()) || !ALLOWED_HOSTS.contains(url.getHost())) {
            throw new IllegalArgumentException("This data source is not allowed.");
        }

        HttpURLConnection connection = (HttpURLConnection) url.openConnection();
        try {
            connection.setRequestMethod("GET");
            connection.setConnectTimeout(CONNECT_TIMEOUT_MS);
            connection.setReadTimeout(READ_TIMEOUT_MS);
            connection.setInstanceFollowRedirects(true);
            applyHeaders(connection, headersJson);

            int status = connection.getResponseCode();
            InputStream stream = status >= 400 ? connection.getErrorStream() : connection.getInputStream();
            String body = readBody(stream);

            return new JSONObject()
                    .put("ok", true)
                    .put("status", status)
                    .put("body", body)
                    .toString();
        } finally {
            connection.disconnect();
        }
    }

    private String createYahooSession() throws Exception {
        String cookie = collectCookie("https://fc.yahoo.com/");
        if (cookie.isEmpty()) cookie = collectCookie("https://finance.yahoo.com/");
        if (cookie.isEmpty()) throw new IOException("Yahoo did not provide a session cookie.");

        HttpURLConnection connection = (HttpURLConnection) new URL(
                "https://query1.finance.yahoo.com/v1/test/getcrumb").openConnection();
        try {
            connection.setRequestMethod("GET");
            connection.setConnectTimeout(CONNECT_TIMEOUT_MS);
            connection.setReadTimeout(READ_TIMEOUT_MS);
            connection.setInstanceFollowRedirects(true);
            connection.setRequestProperty("User-Agent", USER_AGENT);
            connection.setRequestProperty("Accept", "*/*");
            connection.setRequestProperty("Accept-Encoding", "identity");
            connection.setRequestProperty("Cookie", cookie);

            int status = connection.getResponseCode();
            if (status < 200 || status >= 300) {
                throw new IOException("Yahoo session check returned HTTP " + status);
            }
            String crumb = readBody(connection.getInputStream()).trim();
            if (crumb.isEmpty() || crumb.length() > 80 || crumb.matches(".*\\s+.*")) {
                throw new IOException("Yahoo returned an invalid session token.");
            }

            return new JSONObject()
                    .put("ok", true)
                    .put("cookie", cookie)
                    .put("crumb", crumb)
                    .toString();
        } finally {
            connection.disconnect();
        }
    }

    private String collectCookie(String urlText) {
        HttpURLConnection connection = null;
        try {
            connection = (HttpURLConnection) new URL(urlText).openConnection();
            connection.setRequestMethod("GET");
            connection.setConnectTimeout(CONNECT_TIMEOUT_MS);
            connection.setReadTimeout(READ_TIMEOUT_MS);
            connection.setInstanceFollowRedirects(false);
            connection.setRequestProperty("User-Agent", USER_AGENT);
            connection.setRequestProperty("Accept", "*/*");
            connection.setRequestProperty("Accept-Encoding", "identity");

            connection.getResponseCode();
            Map<String, List<String>> headers = connection.getHeaderFields();
            StringBuilder cookies = new StringBuilder();
            for (Map.Entry<String, List<String>> entry : headers.entrySet()) {
                String name = entry.getKey();
                if (name == null || !"set-cookie".equalsIgnoreCase(name)) continue;
                for (String value : entry.getValue()) {
                    if (value == null) continue;
                    int end = value.indexOf(';');
                    String pair = end >= 0 ? value.substring(0, end) : value;
                    if (!pair.trim().isEmpty()) {
                        if (cookies.length() > 0) cookies.append("; ");
                        cookies.append(pair.trim());
                    }
                }
            }
            return cookies.toString();
        } catch (Exception ignored) {
            return "";
        } finally {
            if (connection != null) connection.disconnect();
        }
    }

    private class NativeBridge {
        @JavascriptInterface
        public void requestAsync(String requestId, String url, String headersJson) {
            pool.execute(() -> {
                String payload;
                try {
                    payload = httpRequest(url, headersJson);
                } catch (Exception error) {
                    payload = errorPayload(error.getMessage());
                }
                deliver(requestId, payload);
            });
        }

        @JavascriptInterface
        public void yahooSessionAsync(String requestId) {
            pool.execute(() -> {
                String payload;
                try {
                    payload = createYahooSession();
                } catch (Exception error) {
                    payload = errorPayload(error.getMessage());
                }
                deliver(requestId, payload);
            });
        }

        @JavascriptInterface
        public void engineResult(String requestId, String payload) {
            JSONObject parsed = null;
            try {
                parsed = new JSONObject(payload);
            } catch (Exception ignored) {
                // The callback receives null and shows a friendly error.
            }
            final JSONObject result = parsed;
            runOnUiThread(() -> {
                EngineCallback callback = engineCallbacks.remove(requestId);
                if (callback != null) callback.onResult(result);
            });
        }

        @JavascriptInterface
        public void engineProgress(int percent, String label) {
            runOnUiThread(() -> {
                if (splashView != null && !splashDismissed) splashView.setProgress(percent, label);
            });
        }

        @JavascriptInterface
        public void engineReady() {
            runOnUiThread(() -> {
                engineReady = true;
                if (engineTimeoutRunnable != null) handler.removeCallbacks(engineTimeoutRunnable);
                flushEngineQueue();
            });
        }
    }

    @Override
    protected void onDestroy() {
        AppLock.cancel();
        handler.removeCallbacksAndMessages(null);
        pool.shutdownNow();
        if (engineView != null) {
            engineView.removeJavascriptInterface("StockSathiNative");
            engineView.destroy();
            engineView = null;
        }
        super.onDestroy();
    }
}

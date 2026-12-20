# PratiStock v4.1 — Enhancement Prompt (full list)

Use this prompt with the code in this zip. The zip is PratiStock 4.0.0 (the
current built app). Apply all items below in the next build.

## What Pratik asked for (exact requirements)

- The v4.0 UI is not good. It feels like a web page scrolling only.
- No Material UI feel. No professional background images. No animations.
- No proper icons. No transition effects.
- Pages are too long (long scroll).
- The loading page needs different pages to show, each with its own
  background image. Not one static page.
- Add theme effects. Change theme and icons.
- Do not use too bright colours. Use good looking, modern fonts.
- Look like modern stock apps: Groww, Angel One, Zerodha.
- Add quick effects. Fast transitions.
- Loading must be fast, like AJAX. Load the visible content first. Load the
  rest in the background.
- Also: live charts.
- Main loading page must have many splash screens (multiple pages).
- Do not tell the user on screen that loading needs too much time.
  Think like a normal user.
- Add images, icons, background images, fast transitions and loading effects.
- Give 10 UI ideas, 10 logic/function ideas and 10 loading ideas first,
  then build them.

## 1. UI enhancements (10) — to build

1. Real Material UI: Material 3 style cards, chips, bottom sheets, dialogs
   and ripple. Replace plain rows and long ScrollView pages.
2. Dark, low-brightness theme: deep navy and charcoal base, soft accents.
   Remove bright neon gradients. One calm accent (teal or indigo).
3. Theme switch: light, dark and system mode. Save the choice in the app.
4. Background images and texture: soft market-chart art behind the top of
   each screen. Use a dark overlay so text stays clear.
5. Fixed header, short pages: pin the title and key numbers. Each tab shows
   4–6 short blocks. Move long lists to a detail page.
6. Page transitions: slide and fade between tabs and to detail screens.
   Shared element animation from stock row to stock hero.
7. Animated numbers: price and score count up on load. Green/red flash on
   change.
8. New professional icon set: one consistent outline style. Distinct icons
   for tabs (home, chart, trade, briefcase, settings).
9. Skeleton cards: grey placeholder shapes while data loads. No blank
   screen or spinner-only screen.
10. Typography scale: one clear font family. Strong display numbers, muted
    small labels, even spacing. Fix cramped text on small phones.

## 2. Logic and functionality enhancements (10) — to build

1. Two-step data load: first show price, change and verdict for the Picks
   tab and watchlist. Then load holdings, news and the full 200 list in the
   background.
2. Watchlist: add or remove any stock. Pin it on the Picks tab.
3. Search and sort: search by name, ticker or sector. Sort by score, price
   change, P/E or market cap.
4. Price alerts: pick a stock and a price. The app tells you when the price
   crosses the level.
5. Smarter holding advice: use buy price, quantity, sector weight and risk.
   Warn on too much weight in one sector. Show stop-loss and add-more levels.
6. Paper trade P&L tracking: show day P&L, total P&L, win rate and average
   hold time.
7. Institutional change signal: compare holdings with the last saved
   snapshot. Flag rises and falls in institutional share.
8. Market overview strip: Nifty, Bank Nifty, Sensex and a sector heat map
   at the top.
9. Refresh control: pull to refresh. Show last updated time. Optional
   auto-refresh on open.
10. Offline cache and export: open fast with last data. Export trades and
    holdings as CSV.

## 3. Loading enhancements (10) — to build

1. Multi-page intro loader: four short pages (brand, market data, your
   stocks, ready). Each page has its own background and animation. Advance
   only when each step finishes.
2. Fast start: open the home screen in under 1 second with cached data.
   Fetch fresh data after the screen shows.
3. Parallel data fetch: fetch quotes, holdings and news at the same time,
   not one after another.
4. Smart preload: cache quotes for 5–10 minutes. Reload only what is old.
5. Batched progress: load 10–20 stocks per batch, not all 200 together.
   Show each batch as it lands.
6. Lazy tab loading: load the Paper, My Stocks and More tabs only when the
   user taps them.
7. Skeleton-first layout: show the screen shape at once, then fill it.
8. Smooth splash handoff: the splash fades into the home screen. No white
   flash.
9. Failure recovery: if a batch fails, keep the rest. Add a small retry
   button.
10. Measure and tune: log load time per stage on the phone. Cut slow steps
    until first content shows in under 2 seconds.

## Extra notes from the follow-up message

- Build ALL of the above.
- Add live charts (stock chart with range switch, sparklines, index chart).
- Splash must be multiple different pages, each with its own background.
- Never show text like "first load takes a few seconds" on screen.
- Use real images/icons/background art. Do not leave plain colour blocks.
- Use quick, fast startup and full load in background (AJAX style).
- Keep colours soft, not too bright. Keep fonts clean and modern.

## Technical notes for the next build

- Native Android app, no AndroidX/Material library (platform SDK only).
  Emulate Material 3 with custom drawables, elevation, ripples and
  transitions.
- Build: `./android/build-apk.sh` (uses /tmp/android-build/sdk and jdk if
  present, or set ANDROID_SDK and JAVA_HOME). Output: downloads/PratiStock.apk
- Data engine: hidden WebView runs public/native-engine.js. Add a quick
  payload function (charts only, no fundamentals/analyst/news) and load it
  first. Then load the full dashboard in the background and replace it.
- Yahoo chart API for live charts:
  https://query1.finance.yahoo.com/v8/finance/chart/SYMBOL?range=1mo&interval=1d
  Allowed hosts are listed in MainActivity.ALLOWED_HOSTS.
- Live test harness for the engine: run it with Node and a mocked
  StockSathiNative bridge (real network).
- No phone or emulator is available here. Only compile, signature and
  engine tests can be run. Say so clearly.
- Keep package in.stocksathi.app and the signing key so the new APK installs
  over the old one. Update versionCode/versionName.

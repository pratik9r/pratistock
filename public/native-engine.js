// Android engine. It runs inside the APK's WebView and uses the native Android
// network bridge for HTTP requests, so it needs no server and no API key.
// Scoring is shared with the web server through ../lib/analyze.js.

import { UNIVERSE } from '../lib/universe.js';
import {
  parseAnalyst,
  parseChart,
  parseChartResult,
  parseFundamentals
} from '../lib/market.js';
import { buildResults } from '../lib/analyze.js';
import {
  MARKET_FEEDS,
  buildMarketNews,
  normalizeStockNews,
  parseRssItems
} from '../lib/news.js';

const STOCK_TTL_MS = 10 * 60 * 1000;
const NEWS_TTL_MS = 60 * 1000;
const DASHBOARD_KEY = 'pratistock.nativeDashboard.v3';
const NEWS_KEY = 'pratistock.nativeNews.v3';
const MAX_NEWS_AGE_DAYS = 21;
const CONCURRENCY = 8;
const SPARK_CHUNK_SIZE = 20;
const MAX_STORE_CHARS = 4500000;

const bridge = typeof window !== 'undefined' ? window.StockSathiNative : null;
const pending = new Map();
let requestSeq = 0;

if (typeof window !== 'undefined') {
  window.__stockSathiNativeCallback = (id, payloadText) => {
    const key = String(id);
    const entry = pending.get(key);
    if (!entry) return;
    pending.delete(key);

    let payload;
    try {
      payload = typeof payloadText === 'string' ? JSON.parse(payloadText) : payloadText;
    } catch {
      entry.reject(new Error('The app network layer returned an unreadable response.'));
      return;
    }

    if (!payload || payload.ok === false) {
      entry.reject(new Error(payload?.error || 'Network request failed.'));
      return;
    }
    entry.resolve(payload);
  };
}

function sleep(ms) {
  return new Promise((resolve) => setTimeout(resolve, ms));
}

// Sends a small loading update to the native splash screen.
function reportProgress(percent, label) {
  try {
    if (window.StockSathiNative && typeof window.StockSathiNative.engineProgress === 'function') {
      window.StockSathiNative.engineProgress(Math.max(0, Math.min(100, Math.round(percent))), String(label || ''));
    }
  } catch {
    // Loading progress is optional. The app still loads without it.
  }
}

function callNative(method, ...args) {
  return new Promise((resolve, reject) => {
    if (!bridge || typeof bridge[method] !== 'function') {
      reject(new Error('The Android network bridge is not available.'));
      return;
    }
    const id = String(++requestSeq);
    pending.set(id, { resolve, reject });
    try {
      bridge[method](id, ...args);
    } catch (error) {
      pending.delete(id);
      reject(error);
    }
  });
}

async function nativeGet(url, headers = {}) {
  const response = await callNative('requestAsync', url, JSON.stringify(headers));
  if (!response || typeof response.status !== 'number') {
    throw new Error('The app network layer returned an invalid response.');
  }
  return response;
}

async function nativeGetText(url, headers = {}) {
  const response = await nativeGet(url, headers);
  if (response.status < 200 || response.status >= 300) {
    const error = new Error(`HTTP ${response.status}`);
    error.status = response.status;
    throw error;
  }
  return String(response.body || '');
}

async function nativeGetJson(url, headers = {}) {
  const text = await nativeGetText(url, headers);
  try {
    return JSON.parse(text);
  } catch {
    throw new Error('The data source returned invalid JSON.');
  }
}

async function withRetry(task, attempts = 2) {
  let lastError;
  for (let attempt = 0; attempt < attempts; attempt += 1) {
    try {
      return await task(attempt);
    } catch (error) {
      lastError = error;
      if (error?.status === 401) throw error;
      if (attempt < attempts - 1) await sleep(300);
    }
  }
  throw lastError;
}

function readStore(key) {
  try {
    if (typeof localStorage === 'undefined') return null;
    const raw = localStorage.getItem(key);
    if (!raw) return null;
    const parsed = JSON.parse(raw);
    if (!parsed || !parsed.payload || !Number.isFinite(parsed.storedAt)) return null;
    return parsed;
  } catch {
    return null;
  }
}

function writeStore(key, value) {
  try {
    if (typeof localStorage === 'undefined') return;
    const text = JSON.stringify(value);
    if (text.length > MAX_STORE_CHARS) return;
    localStorage.setItem(key, text);
  } catch {
    // Storage may be full or blocked. The app still works without the cache.
  }
}

async function mapLimit(items, limit, worker) {
  const results = new Array(items.length);
  let next = 0;
  async function run() {
    while (next < items.length) {
      const index = next;
      next += 1;
      results[index] = await worker(items[index], index);
    }
  }
  await Promise.all(Array.from({ length: Math.min(limit, items.length) }, run));
  return results;
}

// ---------- Yahoo session (free cookie + crumb for analyst ratings) ----------

let yahooAuth = null;
let yahooAuthPromise = null;
let yahooAuthFailedAt = 0;

async function getYahooAuth(forceNew = false) {
  if (!forceNew && yahooAuth) return yahooAuth;
  if (!forceNew && yahooAuthPromise) return yahooAuthPromise;
  if (!forceNew && Date.now() - yahooAuthFailedAt < 30000) {
    throw new Error('Yahoo session is unavailable right now.');
  }

  yahooAuthPromise = callNative('yahooSessionAsync')
    .then((result) => {
      if (!result.cookie || !result.crumb) throw new Error('Yahoo did not return a session.');
      yahooAuth = { cookie: result.cookie, crumb: result.crumb };
      yahooAuthFailedAt = 0;
      return yahooAuth;
    })
    .catch((error) => {
      yahooAuthFailedAt = Date.now();
      throw error;
    })
    .finally(() => {
      yahooAuthPromise = null;
    });

  return yahooAuthPromise;
}

// ---------- Price history (Yahoo spark in batches of 20, with single fallback) ----------

function sparkUrl(symbols) {
  const list = symbols.map(encodeURIComponent).join(',');
  return `https://query1.finance.yahoo.com/v7/finance/spark?symbols=${list}&range=1y&interval=1d`;
}

function chartUrl(yahooSymbol) {
  return `https://query1.finance.yahoo.com/v8/finance/chart/${encodeURIComponent(yahooSymbol)}?range=1y&interval=1d`;
}

async function fetchChartsForUniverse(universe) {
  const bySymbol = new Map();
  const chunks = [];
  for (let i = 0; i < universe.length; i += SPARK_CHUNK_SIZE) {
    chunks.push(universe.slice(i, i + SPARK_CHUNK_SIZE));
  }

  await mapLimit(chunks, 5, async (chunk) => {
    const symbols = chunk.map((stock) => `${stock.symbol}.NS`);
    try {
      const json = await withRetry(() => nativeGetJson(sparkUrl(symbols)));
      for (const row of json?.spark?.result || []) {
        const result = row?.response?.[0];
        const symbol = result?.meta?.symbol;
        if (!symbol || bySymbol.has(symbol)) continue;
        try {
          bySymbol.set(symbol, parseChartResult(result));
        } catch {
          // The single fallback below will try this symbol again.
        }
      }
    } catch {
      // Fall back to single chart calls for this chunk.
    }
  });

  const missing = universe.filter((stock) => !bySymbol.has(`${stock.symbol}.NS`));
  await mapLimit(missing, CONCURRENCY, async (stock) => {
    const yahooSymbol = `${stock.symbol}.NS`;
    try {
      const json = await withRetry(() => nativeGetJson(chartUrl(yahooSymbol)));
      bySymbol.set(yahooSymbol, parseChart(json));
    } catch {
      // This stock is skipped and reported in "missing".
    }
  });

  return bySymbol;
}

async function fetchBenchmark() {
  try {
    const json = await withRetry(() =>
      nativeGetJson(
        'https://query1.finance.yahoo.com/v8/finance/chart/%5ENSEI?range=1y&interval=1d'
      )
    );
    const parsed = parseChart(json);
    return { name: 'Nifty 50', price: parsed.price, return6m: parsed.metrics.return6m };
  } catch {
    return null;
  }
}

// ---------- Fundamentals, analyst ratings and company news ----------

function fundamentalsUrl(yahooSymbol, period1, period2) {
  const types = 'quarterlyNetIncome,quarterlyTotalDebt,quarterlyStockholdersEquity,annualNetIncome';
  return (
    `https://query2.finance.yahoo.com/ws/fundamentals-timeseries/v1/finance/timeseries/${encodeURIComponent(yahooSymbol)}` +
    `?symbol=${encodeURIComponent(yahooSymbol)}&type=${types}&period1=${period1}&period2=${period2}`
  );
}

async function fetchFundamentals(stock, period1, period2) {
  try {
    const json = await withRetry(() =>
      nativeGetJson(fundamentalsUrl(`${stock.symbol}.NS`, period1, period2))
    );
    return parseFundamentals(json);
  } catch {
    return null;
  }
}

async function fetchAnalyst(stock) {
  const yahooSymbol = `${stock.symbol}.NS`;

  for (let attempt = 0; attempt < 2; attempt += 1) {
    try {
      const auth = await getYahooAuth(attempt > 0);
      const url =
        `https://query1.finance.yahoo.com/v10/finance/quoteSummary/${encodeURIComponent(yahooSymbol)}` +
        `?modules=financialData,recommendationTrend,majorHoldersBreakdown,summaryDetail` +
        `&crumb=${encodeURIComponent(auth.crumb)}`;
      const response = await nativeGet(url, { Cookie: auth.cookie });
      if (response.status === 401) {
        yahooAuth = null;
        continue;
      }
      if (response.status < 200 || response.status >= 300) continue;
      let json;
      try {
        json = JSON.parse(response.body);
      } catch {
        continue;
      }
      return parseAnalyst(json);
    } catch {
      // Try once more with a fresh session. If it still fails, the rating is neutral.
    }
  }
  return null;
}

async function fetchStockNews(stock) {
  try {
    const query = `${stock.name} stock when:14d`;
    const url =
      `https://news.google.com/rss/search?q=${encodeURIComponent(query)}` +
      '&hl=en-IN&gl=IN&ceid=IN:en';
    const xml = await withRetry(() => nativeGetText(url));
    const items = parseRssItems(xml, { limit: 6, defaultSource: 'Google News' }).filter((item) => {
      if (!item.publishedAt) return true;
      return Date.now() - Date.parse(item.publishedAt) <= MAX_NEWS_AGE_DAYS * 86400000;
    });
    return normalizeStockNews(items);
  } catch {
    return null;
  }
}

async function fetchMarketNewsFeeds() {
  return Promise.all(
    MARKET_FEEDS.map(async (feed) => {
      try {
        const xml = await withRetry(() => nativeGetText(feed.url));
        return {
          source: feed.source,
          items: parseRssItems(xml, { limit: 8, defaultSource: feed.source })
        };
      } catch {
        return { source: feed.source, items: [] };
      }
    })
  );
}

// ---------- Build the dashboard payload ----------

export async function buildDashboard() {
  const startedAt = Date.now();
  const nowSec = Math.floor(startedAt / 1000);
  const period1 = nowSec - 3 * 365 * 86400;
  const period2 = nowSec + 86400;

  reportProgress(6, 'Opening live NSE price feed');
  const benchmarkPromise = fetchBenchmark();
  const feedsPromise = fetchMarketNewsFeeds();
  const charts = await fetchChartsForUniverse(UNIVERSE);

  const withCharts = UNIVERSE.filter((stock) => charts.has(`${stock.symbol}.NS`));
  const missing = UNIVERSE.filter((stock) => !charts.has(`${stock.symbol}.NS`)).map((stock) => ({
    symbol: stock.symbol,
    reason: 'Price data was not available'
  }));
  reportProgress(20, `Prices ready for ${withCharts.length} stocks`);

  let checked = 0;
  const extras = await mapLimit(withCharts, CONCURRENCY, async (stock) => {
    const [fundamentalsResult, analystResult, newsResult] = await Promise.allSettled([
      fetchFundamentals(stock, period1, period2),
      fetchAnalyst(stock),
      fetchStockNews(stock)
    ]);
    checked += 1;
    if (checked % 4 === 0 || checked === withCharts.length) {
      reportProgress(
        20 + (checked / Math.max(1, withCharts.length)) * 68,
        `Reading profit, analyst and institutional data · ${checked}/${withCharts.length}`
      );
    }
    return {
      stock,
      chart: charts.get(`${stock.symbol}.NS`),
      fundamentals: fundamentalsResult.status === 'fulfilled' ? fundamentalsResult.value : null,
      analyst: analystResult.status === 'fulfilled' ? analystResult.value : null,
      news: newsResult.status === 'fulfilled' ? newsResult.value : null
    };
  });

  reportProgress(92, 'Ranking large, midcap and smallcap stocks');
  const [benchmark, feedGroups] = await Promise.all([benchmarkPromise, feedsPromise]);
  const marketNews = buildMarketNews(feedGroups);

  const raw = {
    stocks: extras,
    missing,
    benchmark,
    marketNews: marketNews.items.length ? marketNews : null,
    elapsedMs: Date.now() - startedAt
  };

  return buildResults(raw, { now: Date.now() });
}

// ---------- Cached public functions used by app.js ----------

export async function loadDashboard({ force = false } = {}) {
  const cached = readStore(DASHBOARD_KEY);
  if (!force && cached && Date.now() - cached.storedAt < STOCK_TTL_MS) {
    reportProgress(100, 'Loaded from secure local cache');
    return {
      ...cached.payload,
      cacheStatus: 'hit',
      ttlSeconds: STOCK_TTL_MS / 1000
    };
  }

  try {
    const payload = await buildDashboard();
    writeStore(DASHBOARD_KEY, { storedAt: Date.now(), payload });
    reportProgress(100, 'Ready');
    return {
      ...payload,
      cacheStatus: force ? 'refreshed' : 'miss',
      ttlSeconds: STOCK_TTL_MS / 1000
    };
  } catch (error) {
    if (cached) {
      return {
        ...cached.payload,
        cacheStatus: 'stale-fallback',
        ttlSeconds: STOCK_TTL_MS / 1000,
        warning: 'Fresh data could not be fetched right now. These are the last saved prices.'
      };
    }
    throw error;
  }
}

export async function loadMarketNews({ force = false } = {}) {
  const cached = readStore(NEWS_KEY);
  if (!force && cached && Date.now() - cached.storedAt < NEWS_TTL_MS) {
    return {
      ...cached.payload,
      cacheStatus: 'hit',
      ttlSeconds: NEWS_TTL_MS / 1000
    };
  }

  try {
    const groups = await fetchMarketNewsFeeds();
    const news = buildMarketNews(groups);
    if (news.items.length === 0) throw new Error('No market news items were returned');

    const payload = {
      fetchedAt: news.fetchedAt,
      items: news.items,
      sources: news.sources
    };
    writeStore(NEWS_KEY, { storedAt: Date.now(), payload });
    return {
      ...payload,
      cacheStatus: force ? 'refreshed' : 'miss',
      ttlSeconds: NEWS_TTL_MS / 1000
    };
  } catch (error) {
    if (cached) {
      return {
        ...cached.payload,
        cacheStatus: 'stale-fallback',
        ttlSeconds: NEWS_TTL_MS / 1000,
        warning: 'Fresh news could not be fetched right now. These are the last saved headlines.'
      };
    }
    throw error;
  }
}

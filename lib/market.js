// Fetches public market data from Yahoo Finance and public RSS news feeds.
// No API key is needed.
//
// Prices and history: Yahoo chart / spark endpoints.
// Quarterly or annual results: Yahoo fundamentals timeseries endpoint.
// Analyst ratings: Yahoo quoteSummary endpoint (needs a free Yahoo cookie + crumb).
// Company and market news: Google News RSS, Economic Times RSS and Mint RSS.

import {
  MARKET_FEEDS,
  buildMarketNews,
  normalizeStockNews,
  parseRssItems
} from './news.js';

const HOSTS = ['https://query1.finance.yahoo.com', 'https://query2.finance.yahoo.com'];
const USER_AGENT =
  'Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/124.0 Safari/537.36';
const FETCH_TIMEOUT_MS = 15000;
const CONCURRENCY = 8;
const SPARK_CHUNK_SIZE = 20;
const MAX_NEWS_AGE_DAYS = 21;

function sleep(ms) {
  return new Promise((resolve) => setTimeout(resolve, ms));
}

async function fetchText(url, attempts = 2) {
  let lastError;
  for (let attempt = 0; attempt < attempts; attempt += 1) {
    try {
      const res = await fetch(url, {
        headers: {
          'User-Agent': USER_AGENT,
          Accept: 'application/rss+xml, application/xml, text/xml, */*'
        },
        signal: AbortSignal.timeout(FETCH_TIMEOUT_MS)
      });
      if (!res.ok) throw new Error(`News feed returned HTTP ${res.status}`);
      return await res.text();
    } catch (error) {
      lastError = error;
      if (attempt < attempts - 1) await sleep(350);
    }
  }
  throw lastError;
}

async function fetchJson(path, attempts = 2) {
  let lastError;
  for (let attempt = 0; attempt < attempts; attempt += 1) {
    const host = HOSTS[attempt % HOSTS.length];
    try {
      const res = await fetch(`${host}${path}`, {
        headers: { 'User-Agent': USER_AGENT, Accept: 'application/json' },
        signal: AbortSignal.timeout(FETCH_TIMEOUT_MS)
      });
      if (!res.ok) throw new Error(`Yahoo returned HTTP ${res.status}`);
      const json = await res.json();
      if (json?.chart?.error) throw new Error(json.chart.error.description || 'Yahoo chart error');
      if (json?.spark?.error) throw new Error(json.spark.error.description || 'Yahoo spark error');
      if (json?.timeseries?.error) {
        throw new Error(json.timeseries.error.description || 'Yahoo fundamentals error');
      }
      return json;
    } catch (error) {
      lastError = error;
      if (attempt < attempts - 1) await sleep(350);
    }
  }
  throw lastError;
}

function chartPath(yahooSymbol) {
  return `/v8/finance/chart/${encodeURIComponent(yahooSymbol)}?range=1y&interval=1d`;
}

function sparkPath(yahooSymbols) {
  const symbols = yahooSymbols.map(encodeURIComponent).join(',');
  return `/v7/finance/spark?symbols=${symbols}&range=1y&interval=1d`;
}

function fundamentalsPath(yahooSymbol, period1, period2) {
  // Annual net income is a fallback for the rare company with missing quarterly profit.
  const types = 'quarterlyNetIncome,quarterlyTotalDebt,quarterlyStockholdersEquity,annualNetIncome';
  return (
    `/ws/fundamentals-timeseries/v1/finance/timeseries/${encodeURIComponent(yahooSymbol)}` +
    `?symbol=${encodeURIComponent(yahooSymbol)}&type=${types}&period1=${period1}&period2=${period2}`
  );
}

function quoteSummaryPath(yahooSymbol, crumb) {
  return (
    `/v10/finance/quoteSummary/${encodeURIComponent(yahooSymbol)}` +
    `?modules=financialData,recommendationTrend,majorHoldersBreakdown,summaryDetail` +
    `&crumb=${encodeURIComponent(crumb)}`
  );
}

// Turns one chart-like response (from the chart or spark endpoint) into prices and metrics.
export function parseChartResult(result) {
  if (!result?.meta) throw new Error('Yahoo returned no chart data');

  const meta = result.meta;
  const quote = result.indicators?.quote?.[0] || {};
  const timestamps = result.timestamp || [];
  const points = [];

  for (let i = 0; i < timestamps.length; i += 1) {
    const close = quote.close?.[i];
    if (Number.isFinite(close) && close > 0) points.push({ t: timestamps[i], c: close });
  }
  if (points.length === 0) throw new Error('No price history');

  const closes = points.map((p) => p.c);
  const lastClose = closes[closes.length - 1];
  const price = Number.isFinite(meta.regularMarketPrice) ? meta.regularMarketPrice : lastClose;

  let changePercent = Number.isFinite(meta.regularMarketChangePercent)
    ? meta.regularMarketChangePercent
    : null;
  let change;

  if (Number.isFinite(meta.regularMarketChange)) {
    change = meta.regularMarketChange;
  } else if (changePercent != null && changePercent > -100) {
    // Spark responses do not include the rupee change. Work it out from the percent change.
    const previousClose = price / (1 + changePercent / 100);
    change = price - previousClose;
  } else if (closes.length >= 2) {
    change = price - closes[closes.length - 2];
  } else {
    change = 0;
  }

  if (changePercent == null) {
    const previousClose = price - change;
    changePercent = previousClose ? (change / previousClose) * 100 : 0;
  }

  const average = (n) =>
    closes.length >= n ? closes.slice(-n).reduce((sum, value) => sum + value, 0) / n : null;

  // About six months of trading days.
  const return6m =
    closes.length > 126 ? (lastClose / closes[closes.length - 1 - 126] - 1) * 100 : null;

  return {
    price,
    change,
    changePercent,
    priceTime: meta.regularMarketTime || points[points.length - 1].t,
    metrics: {
      sma50: average(50),
      sma200: average(200),
      return6m,
      high52: Math.max(...closes.slice(-252)),
      low52: Math.min(...closes.slice(-252))
    }
  };
}

export function parseChart(json) {
  const result = json?.chart?.result?.[0];
  if (!result?.meta) throw new Error('Yahoo returned no chart data');
  return parseChartResult(result);
}

function readSeries(result, key) {
  const row = (result || []).find((item) => Array.isArray(item?.[key]));
  if (!row) return [];
  const byDate = new Map();
  for (const entry of row[key]) {
    const value = entry?.reportedValue?.raw;
    if (entry?.asOfDate && Number.isFinite(value)) byDate.set(entry.asOfDate, value);
  }
  return [...byDate.entries()]
    .map(([date, value]) => ({ date, value }))
    .sort((a, b) => a.date.localeCompare(b.date));
}

// Turns the fundamentals response into clean, date-sorted series.
export function parseFundamentals(json) {
  const result = json?.timeseries?.result;
  if (!Array.isArray(result)) throw new Error('Yahoo returned no fundamentals');
  return {
    netIncome: readSeries(result, 'quarterlyNetIncome'),
    netIncomeAnnual: readSeries(result, 'annualNetIncome'),
    totalDebt: readSeries(result, 'quarterlyTotalDebt'),
    equity: readSeries(result, 'quarterlyStockholdersEquity')
  };
}

function rawNumber(value) {
  if (typeof value === 'number' && Number.isFinite(value)) return value;
  if (value && typeof value === 'object' && Number.isFinite(value.raw)) return value.raw;
  return null;
}

// Reads the analyst part of Yahoo's financialData module. When Yahoo leaves the
// rating score blank, we rebuild it from the latest recommendation counts.
export function parseAnalyst(json) {
  const result = json?.quoteSummary?.result?.[0];
  const data = result?.financialData;
  const holders = result?.majorHoldersBreakdown;
  const summary = result?.summaryDetail;
  if (!result) return null;

  const trend = result?.recommendationTrend?.trend?.[0];
  let analystsCount = null;
  let meanFromTrend = null;

  if (trend) {
    const counts = ['strongBuy', 'buy', 'hold', 'sell', 'strongSell'].map((key) =>
      Number.isFinite(trend[key]) ? trend[key] : 0
    );
    const total = counts.reduce((sum, value) => sum + value, 0);
    if (total > 0) {
      analystsCount = total;
      meanFromTrend =
        (counts[0] * 1 + counts[1] * 2 + counts[2] * 3 + counts[3] * 4 + counts[4] * 5) / total;
    }
  }

  let analysts = rawNumber(data?.numberOfAnalystOpinions);
  if (!(analysts > 0) && analystsCount) analysts = analystsCount;

  let ratingMean = rawNumber(data?.recommendationMean);
  if (ratingMean == null) ratingMean = meanFromTrend;

  // Yahoo gives ownership as a fraction (0.24 = 24%). Convert it to percent.
  const fractionPct = (value) => {
    const number = rawNumber(value);
    return number == null ? null : number * 100;
  };

  const parsed = {
    ratingKey: typeof data?.recommendationKey === 'string' ? data.recommendationKey : null,
    ratingMean,
    analysts,
    targetMean: rawNumber(data?.targetMeanPrice),
    targetHigh: rawNumber(data?.targetHighPrice),
    targetLow: rawNumber(data?.targetLowPrice),
    currentPrice: rawNumber(data?.currentPrice),
    institutionsPct: fractionPct(holders?.institutionsPercentHeld),
    insidersPct: fractionPct(holders?.insidersPercentHeld),
    trailingPE: rawNumber(summary?.trailingPE),
    forwardPE: rawNumber(summary?.forwardPE),
    priceToBook: rawNumber(summary?.priceToBook),
    marketCap: rawNumber(summary?.marketCap)
  };

  if (!data && parsed.institutionsPct == null && parsed.trailingPE == null && !parsed.ratingKey) {
    return null;
  }
  return parsed;
}

function extractCookies(response) {
  if (typeof response.headers.getSetCookie === 'function') {
    return response.headers.getSetCookie().map((cookie) => cookie.split(';')[0]);
  }
  const raw = response.headers.get('set-cookie');
  return raw ? [raw.split(';')[0]] : [];
}

let yahooAuth = null;
let yahooAuthPromise = null;
let yahooAuthFailedAt = 0;

async function createYahooAuth() {
  const headers = { 'User-Agent': USER_AGENT, Accept: '*/*' };
  let cookie = '';

  // fc.yahoo.com sets the cookie needed for the crumb.
  try {
    const response = await fetch('https://fc.yahoo.com/', {
      headers,
      redirect: 'manual',
      signal: AbortSignal.timeout(FETCH_TIMEOUT_MS)
    });
    cookie = extractCookies(response).join('; ');
  } catch {
    cookie = '';
  }

  if (!cookie) {
    try {
      const response = await fetch('https://finance.yahoo.com/', {
        headers,
        redirect: 'manual',
        signal: AbortSignal.timeout(FETCH_TIMEOUT_MS)
      });
      cookie = extractCookies(response).join('; ');
    } catch {
      cookie = '';
    }
  }

  if (!cookie) throw new Error('Yahoo did not provide a session cookie');

  const crumbResponse = await fetch('https://query1.finance.yahoo.com/v1/test/getcrumb', {
    headers: { ...headers, Cookie: cookie },
    signal: AbortSignal.timeout(FETCH_TIMEOUT_MS)
  });
  if (!crumbResponse.ok) throw new Error(`Yahoo crumb returned HTTP ${crumbResponse.status}`);
  const crumb = (await crumbResponse.text()).trim();
  if (!crumb || crumb.length > 80 || /\s/.test(crumb)) throw new Error('Yahoo returned an invalid crumb');

  return { cookie, crumb };
}

async function getYahooAuth(forceNew = false) {
  if (!forceNew && yahooAuth) return yahooAuth;
  if (!forceNew && yahooAuthPromise) return yahooAuthPromise;
  if (!forceNew && Date.now() - yahooAuthFailedAt < 30000) {
    throw new Error('Yahoo session is unavailable right now');
  }

  yahooAuthPromise = createYahooAuth()
    .then((auth) => {
      yahooAuth = auth;
      yahooAuthFailedAt = 0;
      return auth;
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

async function fetchAnalyst(stock) {
  const yahooSymbol = `${stock.symbol}.NS`;

  for (let attempt = 0; attempt < 2; attempt += 1) {
    try {
      const auth = await getYahooAuth(attempt > 0);
      const response = await fetch(`https://query1.finance.yahoo.com${quoteSummaryPath(yahooSymbol, auth.crumb)}`, {
        headers: { 'User-Agent': USER_AGENT, Accept: 'application/json', Cookie: auth.cookie },
        signal: AbortSignal.timeout(FETCH_TIMEOUT_MS)
      });
      if (response.status === 401) {
        yahooAuth = null;
        continue;
      }
      if (!response.ok) throw new Error(`Yahoo ratings returned HTTP ${response.status}`);
      const json = await response.json();
      return parseAnalyst(json);
    } catch {
      // Try once more with a fresh session. If it still fails, the stock gets a neutral rating.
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
    const xml = await fetchText(url);
    const items = parseRssItems(xml, { limit: 6, defaultSource: 'Google News' }).filter((item) => {
      if (!item.publishedAt) return true;
      return Date.now() - Date.parse(item.publishedAt) <= MAX_NEWS_AGE_DAYS * 86400000;
    });
    return normalizeStockNews(items);
  } catch {
    return null;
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

async function fetchChartsForUniverse(universe) {
  const bySymbol = new Map();
  const chunks = [];
  for (let i = 0; i < universe.length; i += SPARK_CHUNK_SIZE) {
    chunks.push(universe.slice(i, i + SPARK_CHUNK_SIZE));
  }

  await mapLimit(chunks, 4, async (chunk) => {
    const yahooSymbols = chunk.map((stock) => `${stock.symbol}.NS`);
    try {
      const json = await fetchJson(sparkPath(yahooSymbols));
      for (const row of json?.spark?.result || []) {
        const result = row?.response?.[0];
        const symbol = result?.meta?.symbol;
        if (!symbol || bySymbol.has(symbol)) continue;
        try {
          bySymbol.set(symbol, parseChartResult(result));
        } catch {
          // The individual fallback below will try this symbol again.
        }
      }
    } catch (error) {
      console.error('Spark batch failed, using single chart calls:', error.message);
    }
  });

  // Some symbols may be missing from a batch. Fetch those one by one.
  const missing = universe.filter((stock) => !bySymbol.has(`${stock.symbol}.NS`));
  await mapLimit(missing, CONCURRENCY, async (stock) => {
    const yahooSymbol = `${stock.symbol}.NS`;
    try {
      const json = await fetchJson(chartPath(yahooSymbol));
      bySymbol.set(yahooSymbol, parseChart(json));
    } catch (error) {
      console.error(`Price fetch failed for ${stock.symbol}:`, error.message);
    }
  });

  return bySymbol;
}

async function fetchBenchmark() {
  try {
    const json = await fetchJson(chartPath('^NSEI'));
    const parsed = parseChart(json);
    return { name: 'Nifty 50', price: parsed.price, return6m: parsed.metrics.return6m };
  } catch (error) {
    console.error('Nifty 50 fetch failed:', error.message);
    return null;
  }
}

async function fetchMarketNewsFeeds() {
  const groups = await Promise.all(
    MARKET_FEEDS.map(async (feed) => {
      try {
        const xml = await fetchText(feed.url);
        return {
          source: feed.source,
          items: parseRssItems(xml, { limit: 8, defaultSource: feed.source })
        };
      } catch (error) {
        console.error(`News feed failed (${feed.id}):`, error.message);
        return { source: feed.source, items: [] };
      }
    })
  );
  return groups;
}

// Used by the /api/news endpoint that refreshes fast market news.
export async function fetchMarketNews() {
  const groups = await fetchMarketNewsFeeds();
  const news = buildMarketNews(groups);
  if (news.items.length === 0) throw new Error('No market news items were returned');
  return news;
}

async function fetchStockExtras(stock, period1, period2) {
  const yahooSymbol = `${stock.symbol}.NS`;

  const [fundamentalsResult, analystResult, newsResult] = await Promise.allSettled([
    fetchJson(fundamentalsPath(yahooSymbol, period1, period2)).then(parseFundamentals),
    fetchAnalyst(stock),
    fetchStockNews(stock)
  ]);

  return {
    fundamentals: fundamentalsResult.status === 'fulfilled' ? fundamentalsResult.value : null,
    analyst: analystResult.status === 'fulfilled' ? analystResult.value : null,
    news: newsResult.status === 'fulfilled' ? newsResult.value : null
  };
}

// Fetches the Nifty 50, every stock in the universe, and the fast market news feed.
export async function fetchMarketData(universe) {
  const nowSec = Math.floor(Date.now() / 1000);
  const period1 = nowSec - 3 * 365 * 86400;
  const period2 = nowSec + 86400;

  const benchmarkPromise = fetchBenchmark();
  const feedsPromise = fetchMarketNewsFeeds();
  const charts = await fetchChartsForUniverse(universe);

  const withCharts = universe.filter((stock) => charts.has(`${stock.symbol}.NS`));
  const missing = universe
    .filter((stock) => !charts.has(`${stock.symbol}.NS`))
    .map((stock) => ({ symbol: stock.symbol, reason: 'Price data was not available' }));

  const extras = await mapLimit(withCharts, CONCURRENCY, async (stock) => {
    const extra = await fetchStockExtras(stock, period1, period2);
    return { stock, chart: charts.get(`${stock.symbol}.NS`), ...extra };
  });

  const [benchmark, feedGroups] = await Promise.all([benchmarkPromise, feedsPromise]);
  const marketNews = buildMarketNews(feedGroups);

  return {
    stocks: extras,
    missing,
    benchmark,
    marketNews: marketNews.items.length ? marketNews : null,
    fetchedAtMs: Date.now()
  };
}

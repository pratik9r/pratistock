import express from 'express';
import path from 'node:path';
import { fileURLToPath } from 'node:url';
import { UNIVERSE } from './lib/universe.js';
import { fetchMarketData, fetchMarketNews } from './lib/market.js';
import { buildResults } from './lib/analyze.js';

const __dirname = path.dirname(fileURLToPath(import.meta.url));
const PORT = Number(process.env.PORT) || 3000;
const STOCK_TTL_MS = 10 * 60 * 1000;
const NEWS_TTL_MS = 90 * 1000;
const REFRESH_FAILED_MESSAGE =
  'Fresh data could not be fetched right now. These are the last saved prices.';
const NEWS_FAILED_MESSAGE =
  'Fresh news could not be fetched right now. These are the last saved headlines.';

const app = express();
app.disable('x-powered-by');
app.use(express.static(path.join(__dirname, 'public')));
// The scoring and fetch modules are also served as static files for the Android app.
app.use('/lib', express.static(path.join(__dirname, 'lib')));

// Direct download for the built Android APK.
app.get('/PratiStock.apk', (_req, res) => {
  res.set('Cache-Control', 'no-store');
  res.type('application/vnd.android.package-archive');
  res.download(path.join(__dirname, 'downloads', 'PratiStock.apk'), 'PratiStock.apk');
});
app.get('/StockSathi.apk', (_req, res) => {
  res.set('Cache-Control', 'no-store');
  res.type('application/vnd.android.package-archive');
  res.download(path.join(__dirname, 'downloads', 'PratiStock.apk'), 'PratiStock.apk');
});

let stockCache = null; // { payload, cachedAt }
let stockInFlight = null;
let newsCache = null; // { payload, cachedAt }
let newsInFlight = null;

function withStockCacheInfo(payload, cacheStatus, extra = {}) {
  return { ...payload, cacheStatus, ttlSeconds: STOCK_TTL_MS / 1000, ...extra };
}

function withNewsCacheInfo(payload, cacheStatus, extra = {}) {
  return { ...payload, cacheStatus, ttlSeconds: NEWS_TTL_MS / 1000, ...extra };
}

async function buildFreshPayload() {
  const startedAt = Date.now();
  const raw = await fetchMarketData(UNIVERSE);
  if (raw.stocks.length === 0) {
    throw new Error('Yahoo Finance returned no usable stock data.');
  }
  if (!raw.marketNews && newsCache) raw.marketNews = newsCache.payload;
  raw.elapsedMs = Date.now() - startedAt;
  return buildResults(raw, { now: Date.now() });
}

async function getData(forceRefresh = false) {
  const now = Date.now();
  if (!forceRefresh && stockCache && now - stockCache.cachedAt < STOCK_TTL_MS) {
    return withStockCacheInfo(stockCache.payload, 'hit');
  }
  if (stockInFlight) return stockInFlight;

  stockInFlight = (async () => {
    try {
      const payload = await buildFreshPayload();
      stockCache = { payload, cachedAt: Date.now() };
      return withStockCacheInfo(payload, forceRefresh ? 'refreshed' : 'miss');
    } catch (error) {
      console.error('Market data refresh failed:', error.message);
      if (stockCache) {
        return withStockCacheInfo(stockCache.payload, 'stale-fallback', { warning: REFRESH_FAILED_MESSAGE });
      }
      throw error;
    } finally {
      stockInFlight = null;
    }
  })();

  return stockInFlight;
}

async function getNews(forceRefresh = false) {
  const now = Date.now();
  if (!forceRefresh && newsCache && now - newsCache.cachedAt < NEWS_TTL_MS) {
    return withNewsCacheInfo(newsCache.payload, 'hit');
  }
  if (newsInFlight) return newsInFlight;

  newsInFlight = (async () => {
    try {
      const payload = await fetchMarketNews();
      newsCache = { payload, cachedAt: Date.now() };
      return withNewsCacheInfo(payload, forceRefresh ? 'refreshed' : 'miss');
    } catch (error) {
      console.error('Market news refresh failed:', error.message);
      if (newsCache) {
        return withNewsCacheInfo(newsCache.payload, 'stale-fallback', { warning: NEWS_FAILED_MESSAGE });
      }
      throw error;
    } finally {
      newsInFlight = null;
    }
  })();

  return newsInFlight;
}

app.get('/api/stocks', async (req, res) => {
  const forceRefresh = req.query.refresh === '1';
  res.set('Cache-Control', 'no-store');
  try {
    const data = await getData(forceRefresh);
    if (!data.marketNews) {
      try {
        const news = await getNews(forceRefresh);
        data.marketNews = {
          fetchedAt: news.fetchedAt,
          items: news.items,
          sources: news.sources
        };
      } catch {
        // The stock list still works without the market news strip.
      }
    }
    res.json(data);
  } catch (error) {
    console.error('Could not serve /api/stocks:', error.message);
    res.status(503).json({
      error: 'Could not fetch market data right now. Please wait a moment and try again.'
    });
  }
});

app.get('/api/news', async (req, res) => {
  const forceRefresh = req.query.refresh === '1';
  res.set('Cache-Control', 'no-store');
  try {
    const news = await getNews(forceRefresh);
    res.json(news);
  } catch (error) {
    console.error('Could not serve /api/news:', error.message);
    res.status(503).json({
      error: 'Could not fetch market news right now. Please try again in a moment.'
    });
  }
});

app.get('/api/health', (_req, res) => {
  res.json({
    ok: true,
    cached: Boolean(stockCache),
    newsCached: Boolean(newsCache),
    stockTtlSeconds: STOCK_TTL_MS / 1000,
    newsTtlSeconds: NEWS_TTL_MS / 1000
  });
});

app.listen(PORT, '0.0.0.0', () => {
  console.log(`Stock Sathi is running at http://localhost:${PORT}`);
  // Warm the cache in the background so the first page load is quick.
  getNews(false).catch((error) => console.error('News warm-up failed:', error.message));
  getData(false).catch((error) => console.error('Warm-up failed:', error.message));
});

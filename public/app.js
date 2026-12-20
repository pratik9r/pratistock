const $ = (id) => document.getElementById(id);

const state = {
  data: null,
  loading: false,
  newsLoading: false,
  marketNews: null,
  newsFetchedAt: 0,
  started: false
};

const inr = new Intl.NumberFormat('en-IN', {
  style: 'currency',
  currency: 'INR',
  minimumFractionDigits: 2,
  maximumFractionDigits: 2
});

const dateTimeFmt = new Intl.DateTimeFormat('en-IN', {
  timeZone: 'Asia/Kolkata',
  day: 'numeric',
  month: 'short',
  year: 'numeric',
  hour: 'numeric',
  minute: '2-digit',
  hour12: true
});

const dateFmt = new Intl.DateTimeFormat('en-IN', {
  timeZone: 'Asia/Kolkata',
  day: 'numeric',
  month: 'short',
  year: 'numeric'
});

const ICONS = {
  good: '<svg viewBox="0 0 20 20" fill="none" aria-hidden="true"><path d="M4.6 10.4l3.4 3.4 7.4-7.8" stroke="currentColor" stroke-width="2.1" stroke-linecap="round" stroke-linejoin="round"/></svg>',
  neutral:
    '<svg viewBox="0 0 20 20" fill="none" aria-hidden="true"><path d="M5 10h10" stroke="currentColor" stroke-width="2.1" stroke-linecap="round"/></svg>',
  warn: '<svg viewBox="0 0 20 20" fill="none" aria-hidden="true"><path d="M10 4.2l6.2 11.4H3.8L10 4.2z" stroke="currentColor" stroke-width="1.7" stroke-linejoin="round"/><path d="M10 8.3v3.2" stroke="currentColor" stroke-width="1.8" stroke-linecap="round"/><circle cx="10" cy="13.6" r="0.9" fill="currentColor"/></svg>',
  bad: '<svg viewBox="0 0 20 20" fill="none" aria-hidden="true"><path d="M6 6l8 8M14 6l-8 8" stroke="currentColor" stroke-width="2.1" stroke-linecap="round"/></svg>'
};

function escapeHtml(value) {
  return String(value ?? '')
    .replaceAll('&', '&amp;')
    .replaceAll('<', '&lt;')
    .replaceAll('>', '&gt;')
    .replaceAll('"', '&quot;')
    .replaceAll("'", '&#39;');
}

function safeUrl(value) {
  const url = String(value || '').trim();
  return /^https?:\/\//i.test(url) ? url : '#';
}

function fmtDateTime(iso) {
  const date = new Date(iso);
  if (Number.isNaN(date.getTime())) return 'date unavailable';
  return `${dateTimeFmt.format(date)} IST`;
}

function fmtDate(iso) {
  const date = new Date(iso);
  if (Number.isNaN(date.getTime())) return '';
  return dateFmt.format(date);
}

function fmtRelative(iso) {
  const time = Date.parse(iso || '');
  if (!Number.isFinite(time)) return '';
  const diff = Math.max(0, Date.now() - time);
  const minutes = Math.floor(diff / 60000);
  if (minutes < 1) return 'just now';
  if (minutes < 60) return `${minutes} min ago`;
  const hours = Math.floor(minutes / 60);
  if (hours < 24) return `${hours} ${hours === 1 ? 'hour' : 'hours'} ago`;
  const days = Math.floor(hours / 24);
  if (days <= 7) return `${days} ${days === 1 ? 'day' : 'days'} ago`;
  return fmtDate(iso);
}

function fmtPrice(value) {
  return Number.isFinite(value) ? inr.format(value) : '—';
}

function ringColor(verdict) {
  if (verdict === 'strong') return '#0e8461';
  if (verdict === 'watch') return '#d48a1f';
  return '#c75a4c';
}

function signalIcon(status) {
  return ICONS[status] || ICONS.neutral;
}

function hasNativeBridge() {
  return Boolean(typeof window !== 'undefined' && window.StockSathiNative);
}

let nativeEnginePromise = null;
function getNativeEngine() {
  if (!nativeEnginePromise) nativeEnginePromise = import('./native-engine.js');
  return nativeEnginePromise;
}

async function getJson(url, timeoutMs = 120000) {
  const response = await fetch(url, {
    cache: 'no-store',
    headers: { Accept: 'application/json' },
    signal: AbortSignal.timeout(timeoutMs)
  });
  let data = null;
  try {
    data = await response.json();
  } catch {
    data = null;
  }
  if (!response.ok) {
    throw new Error(data?.error || 'Could not load data. Please try again.');
  }
  return data;
}

function changeMarkup(stock) {
  const pct = Number.isFinite(stock.changePercent) ? stock.changePercent : 0;
  const change = Number.isFinite(stock.change) ? stock.change : 0;
  const cls = pct > 0.0001 ? 'up' : pct < -0.0001 ? 'down' : 'flat';
  const arrow = cls === 'up' ? '▲' : cls === 'down' ? '▼' : '•';
  const sign = pct > 0 ? '+' : '';
  const absChange = `${change >= 0 ? '+' : '-'}${inr.format(Math.abs(change))}`;

  return `<span class="change ${cls}" aria-label="${cls === 'up' ? 'Up' : cls === 'down' ? 'Down' : 'Flat'} ${Math.abs(pct).toFixed(2)} percent today">
    <span aria-hidden="true">${arrow}</span>
    <span class="chg-abs">${absChange} </span>(${sign}${pct.toFixed(2)}%)<span class="today"> today</span>
  </span>`;
}

function newsBlock(stock) {
  const news = stock.news || {};
  const headlines = (news.headlines || []).slice(0, 2);
  const tone = news.tone || 'none';
  const list = headlines.length
    ? `<ul class="headline-list">
        ${headlines
          .map(
            (item) => `<li>
              <a href="${escapeHtml(safeUrl(item.link))}" target="_blank" rel="noopener noreferrer">${escapeHtml(item.title)}</a>
              <span class="headline-meta">${escapeHtml(item.source || 'News')}${item.publishedAt ? ` · ${escapeHtml(fmtRelative(item.publishedAt))}` : ''}</span>
            </li>`
          )
          .join('')}
      </ul>`
    : '<p class="no-news">No fresh company headlines were found in the last 14 days.</p>';

  return `<div class="stock-news">
    <div class="stock-news-head">
      <span class="news-label">In the news</span>
      <span class="tone-chip tone-${escapeHtml(tone)}"><i aria-hidden="true"></i>${escapeHtml(news.toneLabel || 'No fresh news')}</span>
    </div>
    ${list}
  </div>`;
}

function renderCard(stock, index) {
  const name = escapeHtml(stock.name);
  const signals = stock.signals
    .map(
      (item) => `
        <li class="signal ${escapeHtml(item.status)}">
          <span class="sig-icon">${signalIcon(item.status)}</span>
          <div class="sig-body">
            <div class="sig-top">
              <span class="sig-label">${escapeHtml(item.label)}</span>
              <span class="sig-pts">${item.points}/${item.maxPoints} pts</span>
            </div>
            <p>${escapeHtml(item.text)}</p>
          </div>
        </li>`
    )
    .join('');

  return `
    <article class="stock-card${index === 0 ? ' rank-one' : ''}" style="--i:${index}"
      aria-label="${name}, rank ${stock.rank}, score ${stock.score} out of 100, ${escapeHtml(stock.verdictLabel)}">
      <div class="card-head">
        <span class="rank-badge" aria-label="Rank ${stock.rank}">#${stock.rank}</span>
        <div class="stock-id">
          <h3>${name}</h3>
          <p class="ticker-line">
            <span class="ticker">${escapeHtml(stock.ticker)}</span>
            <span class="sep" aria-hidden="true">·</span>${escapeHtml(stock.exchange)}
            <span class="sep" aria-hidden="true">·</span>${escapeHtml(stock.sector)}
          </p>
        </div>
        <div class="score-ring" style="--score:${stock.score};--ring:${ringColor(stock.verdict)}"
          role="img" aria-label="Score ${stock.score} out of 100">
          <div class="score-ring-inner"><strong>${stock.score}</strong><span>/100</span></div>
        </div>
      </div>

      <div class="quote-row">
        <span class="verdict-pill verdict-${escapeHtml(stock.verdict)}"><i aria-hidden="true"></i>${escapeHtml(stock.verdictLabel)}</span>
        <div class="price-block">
          <strong class="price">${fmtPrice(stock.price)}</strong>
          ${changeMarkup(stock)}
        </div>
      </div>

      <ul class="signals" aria-label="Signals behind the score">
        ${signals}
      </ul>

      ${newsBlock(stock)}
    </article>`;
}

function renderAllStocks(stocks) {
  const section = $('all-stocks-section');
  section.hidden = false;
  $('allCount').textContent = String(stocks.length);
  $('allStocks').innerHTML = stocks
    .map(
      (stock) => `
        <div class="all-row">
          <span class="all-rank">${stock.rank}</span>
          <div class="all-name">
            <strong>${escapeHtml(stock.name)}</strong>
            <span>${escapeHtml(stock.ticker)} · ${escapeHtml(stock.sector)}</span>
          </div>
          <div class="all-right">
            <span class="all-score" aria-label="Score ${stock.score} out of 100">${stock.score}</span>
            <span class="verdict-pill verdict-${escapeHtml(stock.verdict)} verdict-tiny"><i aria-hidden="true"></i>${escapeHtml(stock.verdictLabel)}</span>
          </div>
        </div>`
    )
    .join('');
}

function renderRejected(items) {
  const section = $('rejected-section');
  const list = $('rejected');
  section.hidden = false;

  if (!items || items.length === 0) {
    list.innerHTML = `
      <div class="empty-state">
        <strong>No stocks fell into the weak zone today.</strong>
        <span>Every stock in the list scored 45 or more. Check the top picks above.</span>
      </div>`;
    return;
  }

  list.innerHTML = items
    .map((item, index) => {
      const reasons = item.reasons
        .map(
          (reason) => `
            <li>
              <span class="${'r-' + escapeHtml(reason.status)}">${signalIcon(reason.status)}</span>
              <span><strong>${escapeHtml(reason.label)}:</strong> ${escapeHtml(reason.text)}</span>
            </li>`
        )
        .join('');

      return `
        <article class="reject-card" style="--i:${index}">
          <div class="reject-head">
            <div class="reject-id">
              <div class="reject-name-line">
                <h3>${escapeHtml(item.name)}</h3>
                <span class="verdict-pill verdict-${escapeHtml(item.verdict)} verdict-small"><i aria-hidden="true"></i>${escapeHtml(item.verdictLabel)}</span>
              </div>
              <p class="ticker-line">
                <span class="ticker">${escapeHtml(item.ticker)}</span>
                <span class="sep" aria-hidden="true">·</span>${escapeHtml(item.sector)}
              </p>
            </div>
            <div class="reject-score" aria-label="Score ${item.score} out of 100">
              <strong>${item.score}</strong><span>score</span>
            </div>
          </div>
          <ul class="reject-reasons">${reasons}</ul>
        </article>`;
    })
    .join('');
}

function renderMarketNews(news) {
  const items = (news?.items || []).slice(0, 6);
  const updated = $('newsUpdated');

  if (items.length === 0) {
    $('marketNews').innerHTML = '<li class="pulse-empty">No market headlines are available right now.</li>';
    updated.textContent = 'News is not available right now.';
    return;
  }

  $('marketNews').innerHTML = items
    .map((item) => {
      const tone = ['positive', 'negative', 'neutral'].includes(item.tone) ? item.tone : 'neutral';
      return `<li class="pulse-item">
        <span class="pulse-dot ${tone}" aria-hidden="true"></span>
        <div class="pulse-body">
          <a href="${escapeHtml(safeUrl(item.link))}" target="_blank" rel="noopener noreferrer">${escapeHtml(item.title)}</a>
          <div class="pulse-meta-line">
            <span class="pulse-source">${escapeHtml(item.source || 'News')}</span>
            <span aria-hidden="true">·</span>
            <time datetime="${escapeHtml(item.publishedAt || '')}" title="${item.publishedAt ? escapeHtml(fmtDateTime(item.publishedAt)) : ''}">${escapeHtml(fmtRelative(item.publishedAt))}</time>
          </div>
        </div>
      </li>`;
    })
    .join('');

  const savedCopy = news.warning || news.cacheStatus === 'stale-fallback';
  updated.textContent = savedCopy
    ? `Saved headlines from ${fmtDateTime(news.fetchedAt)}`
    : `Updated ${fmtDateTime(news.fetchedAt)}`;
  updated.classList.toggle('is-old', Boolean(savedCopy));

  state.marketNews = news;
  state.newsFetchedAt = Date.now();
}

async function refreshNews(force = false) {
  if (state.newsLoading) return;
  state.newsLoading = true;
  $('pulseBadge')?.classList.add('is-refreshing');

  try {
    let news;
    if (hasNativeBridge()) {
      const engine = await getNativeEngine();
      news = await engine.loadMarketNews({ force });
    } else {
      news = await getJson(`/api/news${force ? '?refresh=1' : ''}`, 70000);
    }

    if (news?.items?.length) {
      renderMarketNews(news);
      if (state.data && !state.data.marketNews) state.data.marketNews = news;
    } else if (state.marketNews) {
      $('newsUpdated').textContent = 'Could not refresh headlines just now. Showing earlier headlines.';
    } else {
      renderMarketNews({ items: [], fetchedAt: new Date().toISOString() });
    }
  } catch {
    if (state.marketNews) {
      $('newsUpdated').textContent = 'Could not refresh headlines just now. Showing earlier headlines.';
    } else {
      $('marketNews').innerHTML =
        '<li class="pulse-empty">Market news could not be loaded right now. It will try again shortly.</li>';
      $('newsUpdated').textContent = 'News is not available right now.';
    }
  } finally {
    state.newsLoading = false;
    $('pulseBadge')?.classList.remove('is-refreshing');
  }
}

function renderSummary(data) {
  const { summary, benchmark } = data;

  $('heroCount').textContent = String(summary.total);
  $('statChecked').textContent = String(summary.total);
  $('statStrong').textContent = String(summary.strong);
  $('statAvg').textContent = String(summary.averageScore);

  const note = $('marketNote');
  if (benchmark && Number.isFinite(benchmark.return6m)) {
    const up = benchmark.return6m >= 0;
    const move = Math.abs(benchmark.return6m);
    const moveLabel = move < 0.05 ? 'flat' : `${up ? '▲' : '▼'} ${move.toFixed(1)}%`;
    note.innerHTML = `
      <span>Nifty 50, 6 months:</span>
      <span class="market-chip${up ? '' : ' down'}">${escapeHtml(moveLabel)}</span>
      <span>${summary.strong} of ${summary.total} stocks look strong today.</span>`;
  } else {
    note.textContent = 'Nifty 50 data is not available today, so momentum scores use price history only.';
  }
}

function renderStamp(data) {
  const stamp = $('stamp');
  const isFallback = data.cacheStatus === 'stale-fallback';
  const isStale = Boolean(data.stale) || isFallback;
  stamp.classList.toggle('stale', isStale);

  let detail = data.marketClosed
    ? 'Market is closed. These are the last traded prices.'
    : 'Latest available prices from NSE.';
  detail += ` Last checked ${fmtDateTime(data.fetchedAt)}.`;
  if (data.summary.total < data.summary.universeSize) {
    detail += ` ${data.summary.total} of ${data.summary.universeSize} stocks checked.`;
  }

  $('priceAsOf').textContent = `Prices as of ${fmtDateTime(data.dataAsOf)}`;
  $('fetchedAt').textContent = detail;
}

function showNotice(type, html) {
  const notice = $('notice');
  notice.className = `notice ${type}`;
  notice.innerHTML = `<span>${html}</span><button type="button" data-retry>Try again</button>`;
  notice.hidden = false;
  notice.querySelector('[data-retry]')?.addEventListener('click', () => loadData(true));
}

function hideNotice() {
  const notice = $('notice');
  notice.hidden = true;
  notice.innerHTML = '';
}

function renderWarnings(data) {
  if (data.cacheStatus === 'stale-fallback') {
    showNotice(
      'warn',
      `${escapeHtml(data.warning || 'Fresh data could not be fetched.')} Prices are from <strong>${fmtDateTime(data.dataAsOf)}</strong>.`
    );
    return;
  }
  if (data.stale) {
    showNotice(
      'warn',
      `These prices are from <strong>${fmtDateTime(data.dataAsOf)}</strong> and may be out of date. Tap Refresh to try again.`
    );
    return;
  }
  hideNotice();
}

function renderData(data) {
  state.data = data;
  renderSummary(data);
  renderStamp(data);
  renderWarnings(data);

  const picks = $('picks');
  picks.setAttribute('aria-busy', 'false');
  picks.innerHTML = data.stocks.slice(0, 10).map(renderCard).join('');

  renderAllStocks(data.stocks);
  renderRejected(data.rejected);

  if (data.marketNews?.items?.length) renderMarketNews(data.marketNews);
}

function renderFatal(message) {
  $('stamp').classList.add('stale');
  $('priceAsOf').textContent = 'Prices could not be loaded';
  $('fetchedAt').textContent = 'Check your internet connection, then try again.';
  $('marketNote').textContent = 'No stock data to show right now.';

  const picks = $('picks');
  picks.setAttribute('aria-busy', 'false');
  picks.innerHTML = `
    <div class="empty-state">
      <strong>We could not fetch the stock data.</strong>
      <span>${escapeHtml(message || 'The data source did not respond. Please try again in a moment.')}</span>
      <button type="button" data-retry>Try again</button>
    </div>`;
  picks.querySelector('[data-retry]')?.addEventListener('click', () => loadData(true));
  $('all-stocks-section').hidden = true;
  $('rejected-section').hidden = true;
  hideNotice();
}

function setLoading(isLoading, force) {
  state.loading = isLoading;
  const button = $('refreshBtn');
  button.disabled = isLoading;
  button.classList.toggle('is-loading', isLoading);
  button.setAttribute('aria-busy', String(isLoading));
  button.querySelector('.refresh-label').textContent = isLoading
    ? force
      ? 'Refreshing…'
      : 'Checking…'
    : 'Refresh';
}

async function loadData(force) {
  if (state.loading) return;
  setLoading(true, force);

  try {
    let data;
    if (hasNativeBridge()) {
      const engine = await getNativeEngine();
      data = await engine.loadDashboard({ force });
    } else {
      data = await getJson(`/api/stocks${force ? '?refresh=1' : ''}`);
    }
    renderData(data);
    if (!state.marketNews) refreshNews(false);
  } catch (error) {
    const message = error?.name === 'TimeoutError' ? 'The request took too long. Please try again.' : error.message;
    if (state.data) {
      showNotice('error', `${escapeHtml(message)}`);
    } else {
      renderFatal(message);
    }
  } finally {
    setLoading(false, force);
  }
}

$('refreshBtn').addEventListener('click', () => loadData(true));

function startNewsPolling() {
  window.setInterval(() => {
    if (document.hidden || state.loading || state.newsLoading) return;
    refreshNews(false);
  }, 60000);

  document.addEventListener('visibilitychange', () => {
    if (!document.hidden && !state.loading && !state.newsLoading && Date.now() - state.newsFetchedAt > 60000) {
      refreshNews(false);
    }
  });
}

if (!state.started) {
  state.started = true;
  startNewsPolling();
  if (!hasNativeBridge()) refreshNews(false);
  loadData(false);
}

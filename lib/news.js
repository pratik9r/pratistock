// News helpers shared by the web server and the Android app.
// Reads public RSS feeds (no API key) and gives headlines a simple tone.
// The tone check is a keyword count, not a deep reading of the article.

export const MARKET_FEEDS = [
  {
    id: 'et-markets',
    source: 'Economic Times',
    url: 'https://economictimes.indiatimes.com/markets/rssfeeds/1977021501.cms'
  },
  {
    id: 'et-stocks',
    source: 'Economic Times',
    url: 'https://economictimes.indiatimes.com/markets/stocks/rssfeeds/2146842.cms'
  },
  {
    id: 'livemint',
    source: 'Mint',
    url: 'https://www.livemint.com/rss/markets'
  },
  {
    id: 'google-news',
    source: 'Google News',
    url: 'https://news.google.com/rss/search?q=Indian+stock+market+when:1d&hl=en-IN&gl=IN&ceid=IN:en'
  }
];

const POSITIVE_WORDS =
  /\b(?:rally|rallies|rallied|surge|surges|surged|soar|soars|soared|jump|jumps|jumped|gain|gains|gained|rise|rises|rose|climb|climbs|climbed|record high|52[- ]week high|all[- ]time high|upgrade|upgrades|upgraded|outperform|outperforms|outperformed|strong buy|buy|buys|beats|beat|profit growth|profit rises|profit jumps|order win|wins|won|expansion|bonus issue|stock split|dividend|raises? target|raised target|raises? guidance|positive|bullish|breakout|turnaround|approval|partnership|tops|higher|accelerates?|momentum|recovery|rebound|rebounds)\b/gi;

const NEGATIVE_WORDS =
  /\b(?:fall|falls|fell|fallen|drop|drops|dropped|slip|slips|slipped|slump|slumps|slumped|plunge|plunges|plunged|tumble|tumbles|tumbled|crash|crashes|crashed|decline|declines|declined|loss|losses|weak|weaker|weakens|weakened|downgrade|downgrades|downgraded|underperform|underperforms|sell|sells|cut|cuts|probe|fraud|lawsuit|penalty|fine|fined|recall|layoff|layoffs|slowdown|pressure|default|resign|resigns|resigned|miss|misses|missed|lower|warning|warns|bearish|negative|drag|drags|concern|concerns|worries|fear|fears|slashes|slashed|slide|slides|slid|plaintiff|insolvency|bankruptcy|halt|halts|suspended)\b/gi;

function decodeXml(value) {
  return String(value || '')
    .replace(/<!\[CDATA\[([\s\S]*?)\]\]>/g, '$1')
    .replace(/&#x([0-9a-f]+);/gi, (_, hex) => String.fromCodePoint(parseInt(hex, 16)))
    .replace(/&#(\d+);/g, (_, num) => String.fromCodePoint(Number(num)))
    .replace(/&nbsp;/g, ' ')
    .replace(/&quot;/g, '"')
    .replace(/&apos;/g, "'")
    .replace(/&lt;/g, '<')
    .replace(/&gt;/g, '>')
    .replace(/&amp;/g, '&')
    .replace(/\s+/g, ' ')
    .trim();
}

function tagText(block, tag) {
  const match = block.match(new RegExp(`<${tag}(?:\\s[^>]*)?>([\\s\\S]*?)</${tag}>`, 'i'));
  return match ? decodeXml(match[1]) : '';
}

function cleanTitle(title, source) {
  let text = title.replace(/\s+/g, ' ').trim();
  if (source) {
    const suffix = ` - ${source}`;
    if (text.toLowerCase().endsWith(suffix.toLowerCase())) {
      text = text.slice(0, -suffix.length).trim();
    }
  }
  return text;
}

export function scoreHeadline(title) {
  const text = String(title || '');
  const positive = (text.match(POSITIVE_WORDS) || []).length;
  const negative = (text.match(NEGATIVE_WORDS) || []).length;
  return positive - negative;
}

export function headlineTone(title) {
  const score = scoreHeadline(title);
  if (score > 0) return 'positive';
  if (score < 0) return 'negative';
  return 'neutral';
}

// Reads RSS items from any of the public feeds. Returns newest first.
export function parseRssItems(xml, { limit = 6, defaultSource = '' } = {}) {
  const items = [];
  const blocks = String(xml || '').match(/<item>[\s\S]*?<\/item>/gi) || [];

  for (const block of blocks) {
    const feedSource = tagText(block, 'source') || defaultSource;
    const title = cleanTitle(tagText(block, 'title'), feedSource);
    const link = tagText(block, 'link');
    if (!title || !link) continue;

    const rawDate = tagText(block, 'pubDate');
    const parsedDate = rawDate ? new Date(rawDate) : null;
    const publishedAt =
      parsedDate && !Number.isNaN(parsedDate.getTime()) ? parsedDate.toISOString() : null;

    items.push({
      title,
      link,
      source: feedSource || 'News',
      publishedAt,
      tone: headlineTone(title)
    });
  }

  items.sort((a, b) => {
    const aTime = a.publishedAt ? Date.parse(a.publishedAt) : 0;
    const bTime = b.publishedAt ? Date.parse(b.publishedAt) : 0;
    return bTime - aTime;
  });

  return items.slice(0, limit);
}

export function summarizeNewsTone(headlines) {
  const counts = { positive: 0, negative: 0, neutral: 0 };
  for (const item of headlines || []) {
    const tone = item?.tone || headlineTone(item?.title);
    if (tone === 'positive') counts.positive += 1;
    else if (tone === 'negative') counts.negative += 1;
    else counts.neutral += 1;
  }
  const total = counts.positive + counts.negative + counts.neutral;

  let tone = 'none';
  if (total > 0) {
    if (counts.positive > counts.negative) tone = 'positive';
    else if (counts.negative > counts.positive) tone = 'negative';
    else if (counts.positive > 0 && counts.negative > 0) tone = 'mixed';
    else tone = 'neutral';
  }

  return { tone, ...counts, total };
}

export function normalizeStockNews(headlines) {
  const list = (headlines || []).slice(0, 4).map((item) => ({
    title: item.title,
    link: item.link,
    source: item.source || 'News',
    publishedAt: item.publishedAt || null,
    tone: item.tone || headlineTone(item.title)
  }));
  return { ...summarizeNewsTone(list), headlines: list };
}

// Merges several market feeds, removes duplicate titles and keeps the newest items.
export function buildMarketNews(feedGroups, fetchedAtMs = Date.now()) {
  const seen = new Set();
  const merged = [];
  const sources = new Set();

  for (const group of feedGroups || []) {
    for (const item of group.items || []) {
      const key = item.title
        .toLowerCase()
        .replace(/[^a-z0-9]+/g, ' ')
        .trim();
      if (!key || seen.has(key)) continue;
      seen.add(key);
      if (item.source) sources.add(item.source);
      merged.push(item);
    }
  }

  merged.sort((a, b) => {
    const aTime = a.publishedAt ? Date.parse(a.publishedAt) : 0;
    const bTime = b.publishedAt ? Date.parse(b.publishedAt) : 0;
    return bTime - aTime;
  });

  return {
    fetchedAt: new Date(fetchedAtMs).toISOString(),
    items: merged.slice(0, 14),
    sources: [...sources]
  };
}

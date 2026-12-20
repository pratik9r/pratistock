// Scoring rules. Every stock gets five tests, each worth up to 20 points:
// price trend, 6-month momentum, profit growth, debt, and analyst + news view.
// The rules are deliberately simple and written in plain English.

const MAX_POINTS = 20;
const DAY_MS = 86400000;
const inr0 = new Intl.NumberFormat('en-IN', { maximumFractionDigits: 0 });

const RATING_LABELS = {
  strong_buy: 'Strong Buy',
  buy: 'Buy',
  hold: 'Hold',
  underperform: 'Underperform',
  sell: 'Sell'
};

const RATING_BASE_POINTS = {
  strong_buy: 12,
  buy: 11,
  hold: 7,
  underperform: 3,
  sell: 2
};

const NEWS_TONE_LABELS = {
  positive: 'Positive news',
  negative: 'Negative news',
  mixed: 'Mixed news',
  neutral: 'Neutral news',
  none: 'No fresh news'
};

// Yahoo often returns recommendationKey "none" for Indian stocks even when it has a
// numeric analyst score. In that case, work out the rating band from the score.
function resolveRatingKey(analyst) {
  const key = analyst?.ratingKey;
  if (key && RATING_LABELS[key]) return key;
  const mean = analyst?.ratingMean;
  if (!Number.isFinite(mean)) return null;
  if (mean <= 1.5) return 'strong_buy';
  if (mean <= 2.5) return 'buy';
  if (mean <= 3.5) return 'hold';
  if (mean <= 4.5) return 'underperform';
  return 'sell';
}

function round(value, digits = 2) {
  if (!Number.isFinite(value)) return null;
  const factor = 10 ** digits;
  return Math.round(value * factor) / factor;
}

function signal(key, label, text, status, points) {
  return { key, label, text, status, points, maxPoints: MAX_POINTS };
}

export function verdictFor(score) {
  if (score >= 70) return { verdict: 'strong', verdictLabel: 'Looks strong' };
  if (score >= 45) return { verdict: 'watch', verdictLabel: 'Watch it' };
  return { verdict: 'avoid', verdictLabel: 'Avoid' };
}

function percentMove(pct) {
  const value = Math.abs(round(pct, 1));
  if (value < 0.05) return 'right at';
  return `${value.toFixed(1)}% ${pct > 0 ? 'above' : 'below'}`;
}

function shortMove(pct) {
  const value = Math.abs(round(pct, 1));
  if (value < 0.05) return 'nearly flat';
  return `${pct > 0 ? 'up' : 'down'} ${value.toFixed(1)}%`;
}

function trendSignal(chart) {
  const price = chart.price;
  const { sma50, sma200 } = chart.metrics;
  const label = 'Price trend';

  if (sma50 == null && sma200 == null) {
    return signal('trend', label, 'There is not enough price history to check the trend yet.', 'neutral', 10);
  }

  if (sma50 != null && sma200 == null) {
    const above50 = price > sma50;
    const diff = (price / sma50 - 1) * 100;
    return signal(
      'trend',
      label,
      `Price is ${percentMove(diff)} its 50-day average. There is not enough history to check the 200-day average.`,
      above50 ? 'good' : 'warn',
      above50 ? 12 : 4
    );
  }

  if (sma50 == null && sma200 != null) {
    const above200 = price > sma200;
    const diff = (price / sma200 - 1) * 100;
    return signal(
      'trend',
      label,
      `Price is ${percentMove(diff)} its 200-day average. There is not enough history to check the 50-day average.`,
      above200 ? 'good' : 'warn',
      above200 ? 8 : 4
    );
  }

  const above50 = price > sma50;
  const above200 = price > sma200;
  const diff50 = (price / sma50 - 1) * 100;
  const diff200 = (price / sma200 - 1) * 100;

  if (above50 && above200) {
    return signal(
      'trend',
      label,
      `Price is ${percentMove(diff50)} its 50-day average and ${percentMove(diff200)} its 200-day average.`,
      'good',
      20
    );
  }
  if (!above50 && !above200) {
    return signal(
      'trend',
      label,
      `Price is ${percentMove(diff50)} its 50-day average and ${percentMove(diff200)} its 200-day average.`,
      'bad',
      0
    );
  }
  return signal(
    'trend',
    label,
    `Price is ${percentMove(diff50)} its 50-day average, but ${percentMove(diff200)} its 200-day average.`,
    'warn',
    above50 ? 11 : 8
  );
}

function momentumSignal(chart, benchmark) {
  const label = '6-month momentum';
  const stockReturn = chart.metrics.return6m;
  if (stockReturn == null) {
    return signal('momentum', label, 'There is not enough price history to measure 6-month momentum.', 'neutral', 10);
  }

  const stockText = shortMove(stockReturn);
  const benchReturn = benchmark?.return6m;

  if (benchReturn == null) {
    const positive = stockReturn > 0;
    return signal(
      'momentum',
      label,
      `The stock is ${stockText} over 6 months. The Nifty 50 comparison is not available right now.`,
      positive ? 'good' : 'bad',
      positive ? (stockReturn > 10 ? 16 : 13) : 3
    );
  }

  const diff = stockReturn - benchReturn;
  let relation;
  let ahead = false;
  if (diff > 0.1) {
    relation = 'ahead of';
    ahead = true;
  } else if (diff < -0.1) {
    relation = 'behind';
  } else {
    relation = 'roughly in line with';
  }
  const inLine = relation === 'roughly in line with';

  let points;
  let status;
  if (stockReturn > 0 && ahead) {
    points = 20;
    status = 'good';
  } else if (stockReturn > 0 && inLine) {
    points = 13;
    status = 'neutral';
  } else if (stockReturn > 0) {
    points = 11;
    status = 'neutral';
  } else if (ahead) {
    points = 6;
    status = 'neutral';
  } else if (inLine) {
    points = 4;
    status = 'neutral';
  } else {
    points = 2;
    status = 'bad';
  }

  return signal(
    'momentum',
    label,
    `The stock is ${stockText} over 6 months, ${relation} the Nifty 50 (${shortMove(benchReturn)}).`,
    status,
    points
  );
}

function findYearAgo(series) {
  if (!Array.isArray(series) || series.length < 2) return null;
  const latest = series[series.length - 1];
  const target = new Date(`${latest.date}T00:00:00Z`);
  target.setUTCFullYear(target.getUTCFullYear() - 1);

  let best = null;
  let bestDiff = Infinity;
  for (let i = series.length - 2; i >= 0; i -= 1) {
    const time = new Date(`${series[i].date}T00:00:00Z`).getTime();
    const diff = Math.abs(time - target.getTime());
    if (diff < bestDiff) {
      bestDiff = diff;
      best = series[i];
    }
  }
  if (best && bestDiff <= 75 * DAY_MS) return best;
  // Four quarters back is also about one year.
  return series.length >= 5 ? series[series.length - 5] : null;
}

function monthYear(date) {
  const parsed = new Date(`${date}T00:00:00Z`);
  if (Number.isNaN(parsed.getTime())) return null;
  return parsed.toLocaleDateString('en-IN', {
    month: 'short',
    year: 'numeric',
    timeZone: 'UTC'
  });
}

// Prefer the latest quarter. If Yahoo has no usable quarterly comparison,
// fall back to the latest full year so one data gap does not hide the profit trend.
function selectProfitData(fundamentals) {
  const candidates = [
    { series: fundamentals?.netIncome, isAnnual: false },
    { series: fundamentals?.netIncomeAnnual, isAnnual: true }
  ];
  for (const { series, isAnnual } of candidates) {
    const latest = series?.[series.length - 1];
    const prior = findYearAgo(series);
    if (latest && prior) return { latest, prior, isAnnual };
  }
  return null;
}

function profitSignal(fundamentals) {
  const label = 'Profit growth';
  const data = selectProfitData(fundamentals);

  if (!data) {
    return signal(
      'profit',
      label,
      'Profit comparison is not available yet, so this test is neutral.',
      'neutral',
      10
    );
  }

  const { latest, prior, isAnnual } = data;
  const periodName = monthYear(latest.date);
  const period = isAnnual
    ? `year ended ${periodName || 'last year'}`
    : `quarter ended ${periodName || 'latest quarter'}`;

  if (prior.value > 0 && latest.value > 0) {
    const growth = ((latest.value - prior.value) / prior.value) * 100;
    // Use the rounded number in both the sentence and the scoring, so the text and points always agree.
    const shownGrowth = Math.round(growth);
    let text;
    if (growth >= 100) text = `Profit more than doubled in the ${period}, up from a year earlier.`;
    else if (shownGrowth > 0) text = `Profit rose ${shownGrowth}% in the ${period}, up from a year earlier.`;
    else if (shownGrowth === 0) text = `Profit was nearly flat in the ${period}, about the same as a year earlier.`;
    else text = `Profit fell ${Math.abs(shownGrowth)}% in the ${period}, down from a year earlier.`;

    let points;
    let status;
    if (shownGrowth >= 20) {
      points = 20;
      status = 'good';
    } else if (shownGrowth >= 5) {
      points = 15;
      status = 'good';
    } else if (shownGrowth >= 0) {
      points = 10;
      status = 'neutral';
    } else if (shownGrowth >= -10) {
      points = 5;
      status = 'warn';
    } else {
      points = 2;
      status = 'bad';
    }
    return signal('profit', label, text, status, points);
  }

  if (prior.value <= 0 && latest.value > 0) {
    return signal(
      'profit',
      label,
      `Profit turned positive in the ${period}, up from a loss a year earlier.`,
      'good',
      18
    );
  }
  if (prior.value > 0 && latest.value <= 0) {
    return signal(
      'profit',
      label,
      `The company posted a loss in the ${period}, down from a profit a year earlier.`,
      'bad',
      2
    );
  }

  const smallerLoss = latest.value > prior.value;
  return signal(
    'profit',
    label,
    smallerLoss
      ? `The loss got smaller in the ${period}, compared with a year earlier.`
      : `The loss got bigger in the ${period}, compared with a year earlier.`,
    smallerLoss ? 'neutral' : 'bad',
    smallerLoss ? 6 : 2
  );
}

function latestDebtToEquity(fundamentals) {
  const debt = fundamentals?.totalDebt;
  const equity = fundamentals?.equity;
  if (!Array.isArray(debt) || !Array.isArray(equity) || debt.length === 0 || equity.length === 0) {
    return null;
  }

  // Prefer a date where both numbers are reported.
  const equityByDate = new Map(equity.map((point) => [point.date, point.value]));
  for (let i = debt.length - 1; i >= 0; i -= 1) {
    const netWorth = equityByDate.get(debt[i].date);
    if (Number.isFinite(netWorth) && netWorth > 0) return debt[i].value / netWorth;
  }

  const lastDebt = debt[debt.length - 1];
  const lastEquity = equity[equity.length - 1];
  const gap = Math.abs(new Date(`${lastDebt.date}T00:00:00Z`) - new Date(`${lastEquity.date}T00:00:00Z`));
  if (lastEquity.value > 0 && gap <= 200 * DAY_MS) return lastDebt.value / lastEquity.value;
  return null;
}

function timesNetWorth(ratio) {
  return ratio < 0.01 ? 'less than 0.01 times' : `${ratio.toFixed(2)} times`;
}

function debtSignal(stock, debtToEquity) {
  const label = 'Debt check';

  if (stock.financial) {
    return signal(
      'debt',
      label,
      'Banks, lenders and insurers borrow money as part of their business, so this test is neutral for them.',
      'neutral',
      10
    );
  }
  if (debtToEquity == null) {
    return signal('debt', label, 'Debt data is not available yet, so this test is neutral.', 'neutral', 10);
  }

  // Use the same two-decimal ratio that the card shows, so the wording and points always agree.
  const ratio = round(debtToEquity, 2);
  const times = timesNetWorth(ratio);
  if (ratio <= 0.25) {
    return signal('debt', label, `Low debt: borrowings are ${times} its net worth.`, 'good', 20);
  }
  if (ratio <= 0.75) {
    return signal('debt', label, `Debt looks manageable: borrowings are ${times} its net worth.`, 'good', 16);
  }
  if (ratio <= 1.25) {
    return signal('debt', label, `Moderate debt: borrowings are ${times} its net worth.`, 'neutral', 10);
  }
  if (ratio <= 2) {
    return signal('debt', label, `High debt: borrowings are ${times} its net worth.`, 'warn', 5);
  }
  return signal('debt', label, `Very high debt: borrowings are ${times} its net worth.`, 'bad', 2);
}

function analystView(analyst, price) {
  const key = resolveRatingKey(analyst);
  const label = RATING_LABELS[key];
  const count = Number.isFinite(analyst?.analysts) ? Math.round(analyst.analysts) : 0;

  if (!label || RATING_BASE_POINTS[key] == null || count < 1) {
    return {
      points: 7,
      status: 'neutral',
      text: 'Analyst views are not available for this stock, so this part is neutral.'
    };
  }

  let points = RATING_BASE_POINTS[key];
  const upside =
    Number.isFinite(analyst.targetMean) && price > 0 ? (analyst.targetMean / price - 1) * 100 : null;

  if (upside != null) {
    if (upside >= 15) points += 2;
    else if (upside >= 5) points += 1;
    else if (upside < -5) points -= 2;
  }
  points = Math.max(0, Math.min(14, points));

  const status = points >= 11 ? 'good' : points >= 6 ? 'neutral' : points >= 3 ? 'warn' : 'bad';
  let text = `Analysts rate it a ${label} (${count} ${count === 1 ? 'analyst' : 'analysts'}).`;

  if (upside != null) {
    if (Math.abs(upside) < 1.5) {
      text += " Their average target price is roughly in line with today's price.";
    } else {
      text += ` Their average target price is ₹${inr0.format(analyst.targetMean)}, about ${Math.abs(
        Math.round(upside)
      )}% ${upside > 0 ? 'above' : 'below'} today's price.`;
    }
  } else {
    text += ' No average target price is available.';
  }

  return { points, status, text };
}

function newsView(news) {
  const total = news?.total || 0;
  if (total === 0) {
    return {
      points: 3,
      status: 'neutral',
      text: 'No fresh news headlines were found in the last 14 days, so the news part is neutral.'
    };
  }

  const positive = news.positive || 0;
  const negative = news.negative || 0;
  const tone = news.tone || 'neutral';
  const word = total === 1 ? 'headline' : 'headlines';
  const verbFor = (count) => (count === 1 ? 'looks' : 'look');

  let counts;
  if (positive > 0 && negative > 0) {
    counts = `${positive} of ${total} recent ${word} ${verbFor(positive)} positive and ${negative} ${verbFor(negative)} negative`;
  } else if (positive > 0) {
    counts = `${positive} of ${total} recent ${word} ${verbFor(positive)} positive`;
  } else if (negative > 0) {
    counts = `${negative} of ${total} recent ${word} ${verbFor(negative)} negative`;
  } else {
    counts = `none of the ${total} recent ${word} had a clear positive or negative tone`;
  }

  if (tone === 'positive') {
    return { points: 6, status: 'good', text: `Recent news looks positive: ${counts}.` };
  }
  if (tone === 'negative') {
    return { points: 0, status: 'bad', text: `Recent news looks negative: ${counts}.` };
  }
  if (tone === 'mixed') {
    return { points: 3, status: 'neutral', text: `Recent news looks mixed: ${counts}.` };
  }
  return { points: 3, status: 'neutral', text: `Recent news looks neutral: ${counts}.` };
}

function outlookSignal(analyst, price, news) {
  const analystPart = analystView(analyst, price);
  const newsPart = newsView(news);
  const points = Math.max(0, Math.min(MAX_POINTS, analystPart.points + newsPart.points));
  const status = points >= 15 ? 'good' : points >= 9 ? 'neutral' : points >= 5 ? 'warn' : 'bad';

  return signal(
    'outlook',
    'Analyst & news view',
    `${analystPart.text} ${newsPart.text}`,
    status,
    points
  );
}

function cleanNews(news) {
  if (!news) {
    return {
      tone: 'none',
      toneLabel: NEWS_TONE_LABELS.none,
      positive: 0,
      negative: 0,
      neutral: 0,
      total: 0,
      headlines: []
    };
  }
  return {
    tone: news.tone || 'neutral',
    toneLabel: NEWS_TONE_LABELS[news.tone] || NEWS_TONE_LABELS.neutral,
    positive: news.positive || 0,
    negative: news.negative || 0,
    neutral: news.neutral || 0,
    total: news.total || 0,
    headlines: (news.headlines || []).slice(0, 4).map((item) => ({
      title: item.title,
      link: item.link,
      source: item.source || 'News',
      publishedAt: item.publishedAt || null,
      tone: item.tone || 'neutral'
    }))
  };
}

export function analyzeStock(stock, chart, fundamentals, analyst, news, benchmark) {
  const { sma50, sma200, return6m } = chart.metrics;
  const profitData = selectProfitData(fundamentals);
  const latest = profitData?.latest ?? null;
  const debtToEquity = latestDebtToEquity(fundamentals);
  const cleanNewsData = cleanNews(news);

  const signals = [
    trendSignal(chart),
    momentumSignal(chart, benchmark),
    profitSignal(fundamentals),
    debtSignal(stock, debtToEquity),
    outlookSignal(analyst, chart.price, news)
  ];

  const score = signals.reduce((sum, item) => sum + item.points, 0);
  const { verdict, verdictLabel } = verdictFor(score);
  const weakSignals = signals
    .filter((item) => item.status === 'bad' || item.status === 'warn')
    .sort((a, b) => a.points - b.points);

  const profitGrowthPct =
    profitData && profitData.prior.value > 0 && profitData.latest.value > 0
      ? ((profitData.latest.value - profitData.prior.value) / profitData.prior.value) * 100
      : null;

  const ratingKey = resolveRatingKey(analyst);
  const upsidePct =
    Number.isFinite(analyst?.targetMean) && chart.price > 0
      ? (analyst.targetMean / chart.price - 1) * 100
      : null;

  return {
    symbol: stock.symbol,
    ticker: stock.symbol,
    exchange: 'NSE',
    name: stock.name,
    sector: stock.sector,
    cap: stock.cap || 'large',
    financial: Boolean(stock.financial),
    price: round(chart.price, 2),
    change: round(chart.change, 2),
    changePercent: round(chart.changePercent, 2),
    currency: 'INR',
    priceTime: new Date(chart.priceTime * 1000).toISOString(),
    score,
    verdict,
    verdictLabel,
    signals,
    weakSignals,
    analyst: {
      ratingKey,
      ratingLabel: ratingKey ? RATING_LABELS[ratingKey] : null,
      analysts: Number.isFinite(analyst?.analysts) ? Math.round(analyst.analysts) : 0,
      targetMean: round(analyst?.targetMean, 2),
      upsidePct: round(upsidePct, 2)
    },
    news: cleanNewsData,
    holdings: {
      institutionsPct: round(analyst?.institutionsPct, 1),
      insidersPct: round(analyst?.insidersPct, 1)
    },
    valuation: {
      trailingPE: round(analyst?.trailingPE, 1),
      forwardPE: round(analyst?.forwardPE, 1),
      priceToBook: round(analyst?.priceToBook, 2),
      marketCap: round(analyst?.marketCap, 0)
    },
    metrics: {
      priceVs50Pct: sma50 != null ? round((chart.price / sma50 - 1) * 100, 2) : null,
      priceVs200Pct: sma200 != null ? round((chart.price / sma200 - 1) * 100, 2) : null,
      sma50: round(sma50, 2),
      sma200: round(sma200, 2),
      high52: round(chart.metrics.high52, 2),
      low52: round(chart.metrics.low52, 2),
      return6m: round(return6m, 2),
      nifty6m: round(benchmark?.return6m, 2),
      profitGrowthPct: round(profitGrowthPct, 2),
      latestQuarter: latest?.date ?? null,
      profitPeriodType: profitData ? (profitData.isAnnual ? 'annual' : 'quarterly') : null,
      debtToEquity: round(debtToEquity, 2),
      debtToEquityIsNeutralForLender: Boolean(stock.financial),
      analystUpsidePct: round(upsidePct, 2),
      newsTone: cleanNewsData.tone
    }
  };
}

function istDateKey(ms) {
  const parts = new Intl.DateTimeFormat('en-GB', {
    timeZone: 'Asia/Kolkata',
    year: 'numeric',
    month: '2-digit',
    day: '2-digit'
  }).formatToParts(new Date(ms));
  const pick = (type) => parts.find((part) => part.type === type)?.value;
  return `${pick('year')}-${pick('month')}-${pick('day')}`;
}

export function buildResults(raw, { now = Date.now() } = {}) {
  const benchmark = raw.benchmark
    ? { name: 'Nifty 50', price: round(raw.benchmark.price, 2), return6m: round(raw.benchmark.return6m, 2) }
    : null;
  const missing = raw.missing || [];

  const analyzed = raw.stocks.map(({ stock, chart, fundamentals, analyst, news }) =>
    analyzeStock(stock, chart, fundamentals, analyst, news, benchmark)
  );

  analyzed.sort(
    (a, b) =>
      b.score - a.score ||
      (b.metrics.return6m ?? -Infinity) - (a.metrics.return6m ?? -Infinity) ||
      a.symbol.localeCompare(b.symbol)
  );
  analyzed.forEach((item, index) => {
    item.rank = index + 1;
  });

  const priceTimes = raw.stocks.map(({ chart }) => chart.priceTime).filter(Number.isFinite);
  const latestPriceTime = priceTimes.length ? Math.max(...priceTimes) : Math.floor(now / 1000);
  const dataAsOfMs = latestPriceTime * 1000;
  const stale = now - dataAsOfMs > 72 * 3600 * 1000;

  const strong = analyzed.filter((item) => item.verdict === 'strong').length;
  const watch = analyzed.filter((item) => item.verdict === 'watch').length;
  const avoid = analyzed.filter((item) => item.verdict === 'avoid').length;
  const averageScore = analyzed.length
    ? Math.round(analyzed.reduce((sum, item) => sum + item.score, 0) / analyzed.length)
    : 0;
  const withAnalyst = analyzed.filter((item) => item.analyst.ratingLabel && item.analyst.analysts > 0).length;
  const withNews = analyzed.filter((item) => item.news.total > 0).length;

  const rejected = analyzed
    .filter((item) => item.verdict !== 'strong')
    .slice(-6)
    .reverse()
    .map((item) => ({
      symbol: item.symbol,
      ticker: item.ticker,
      name: item.name,
      sector: item.sector,
      rank: item.rank,
      score: item.score,
      verdict: item.verdict,
      verdictLabel: item.verdictLabel,
      reasons: item.weakSignals.length
        ? item.weakSignals.slice(0, 3)
        : [
            {
              key: 'mixed',
              label: 'No single red flag',
              status: 'neutral',
              text: 'No single big red flag today. It simply did not score high enough on the five tests.'
            }
          ]
    }));

  return {
    fetchedAt: new Date(now).toISOString(),
    dataAsOf: new Date(dataAsOfMs).toISOString(),
    stale,
    marketClosed: istDateKey(now) !== istDateKey(dataAsOfMs),
    benchmark,
    marketNews: raw.marketNews || null,
    summary: {
      total: analyzed.length,
      universeSize: analyzed.length + missing.length,
      strong,
      watch,
      avoid,
      averageScore,
      bestScore: analyzed[0]?.score ?? null,
      withAnalyst,
      withNews
    },
    stocks: analyzed,
    rejected,
    meta: {
      sources: [
        'Yahoo Finance (prices, results, analyst ratings)',
        'Google News RSS (company headlines)',
        'Economic Times, Mint and Google News RSS (market news)'
      ],
      exchange: 'NSE',
      cacheMinutes: 10,
      newsCacheSeconds: 90,
      elapsedMs: raw.elapsedMs ?? null,
      missing,
      scoring: { trend: 20, momentum: 20, profit: 20, debt: 20, outlook: 20 }
    }
  };
}

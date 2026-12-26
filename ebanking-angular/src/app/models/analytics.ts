export interface AnalyticsTotals {
  count: number;
  debit: number;
  credit: number;
}

export interface AnalyticsSummary {
  account: string;
  from: string;
  to: string;
  totals: AnalyticsTotals;
}

export interface AnalyticsFilter {
  accountId: string;
  from: string;
  to: string;
}

export interface CreditStatisticsFilter {
  from: string;
  to: string;
}

export interface CreditStatistics {
  total: number;
  pending: number;
  accepted: number;
  refused: number;
  processed: number;

  angular: number;
  telegram: number;

  averageDecisionTimeMs: number | null;
  decisionSampleCount: number;
}

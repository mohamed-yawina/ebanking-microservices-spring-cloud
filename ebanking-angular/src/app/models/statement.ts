export interface StatementSummary {
  id: string;
  accountId: string;
  statementMonth: string;
  openingBalance: number;
  closingBalance: number;
  totalDebit: number;
  totalCredit: number;
  operationCount: number;
  generatedAt: string;
}

export interface StatementOperation {
  operationId: string;
  ledgerSequence: number;
  direction: 'CREDIT' | 'DEBIT';
  amount: number;
  bookedAt: string;
  previousBalance: number;
  resultingBalance: number;
}

export interface StatementDetails {
  statement: StatementSummary;
  operations: StatementOperation[];
}

export interface StatementGenerationResponse {
  month: string;
  jobExecutionId: number;
  status: string;
}
export type CreditStatus = 'PENDING' | 'ACCEPTED' | 'REFUSED';
export type SubmissionChannel = 'ANGULAR' | 'TELEGRAM';

export interface CreditRequest {
  id: string;
  reference: string;
  customerId: number;
  amount: number;
  durationMonths: number;
  status: CreditStatus;
  channel: SubmissionChannel;
  submittedAt: string;
  decidedAt: string | null;
  advisorSubject: string | null;
  decisionReason: string | null;
  version: number;
}

export interface CreditPage {
  content: CreditRequest[];
  page: number;
  size: number;
  totalElements: number;
  totalPages: number;
}

export interface CreditFilters {
  status?: CreditStatus;
  channel?: SubmissionChannel;
  from?: string;
  to?: string;
  page?: number;
  size?: number;
}

import { inject, Injectable } from '@angular/core';
import { map, switchMap } from 'rxjs';
import { CustomerService } from './customer';
import { BankAccountService } from './bank-account';

@Injectable({ providedIn: 'root' })
export class PersonalBankingService {
  private readonly customers = inject(CustomerService);
  private readonly accounts = inject(BankAccountService);

  getProfile() {
    return this.customers.getCurrentCustomer().pipe(map(profile => {
      if (!profile || !Number.isSafeInteger(profile.id) || profile.id <= 0) {
        throw new Error('Invalid customer profile');
      }
      return profile;
    }));
  }

  getOverview() {
    // Obtain the business ID exclusively from the authenticated profile, never from navigation or input.
    return this.getProfile().pipe(switchMap(profile => this.accounts.getAccountsByCustomerId(profile.id).pipe(
      map(accounts => {
        if (!Array.isArray(accounts) || accounts.some(account => account.customerId !== profile.id)) {
          throw new Error('Unexpected account owner');
        }
        return { profile, accounts };
      })
    )));
  }
}

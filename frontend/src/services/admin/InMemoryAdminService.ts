import type { Account } from '../../domain/account';
import { IbanSchema } from '../../domain/iban';
import { mockSession } from '../../mocks/session';
import type { AccountService } from '../accounts/AccountService';
import { ApiError } from '../http/errors';
import type { AdminService } from './AdminService';

/** HTTP'siz sahte yönetici servisi: rol kontrolü backend gibi burada da (ADMIN değilse 403). */
export class InMemoryAdminService implements AdminService {
  readonly #accounts: AccountService;

  constructor(accounts: AccountService) {
    this.#accounts = accounts;
  }

  freeze(iban: string): Promise<Account> {
    return this.#set(iban, 'FROZEN');
  }

  unfreeze(iban: string): Promise<Account> {
    return this.#set(iban, 'ACTIVE');
  }

  async #set(iban: string, status: Account['status']): Promise<Account> {
    if (mockSession.get()?.role !== 'ADMIN') {
      throw new ApiError(403, { code: 'FORBIDDEN', detail: 'Bu işlem için yetkin yok.' });
    }
    return { ...(await this.#accounts.getByIban(IbanSchema.parse(iban))), status };
  }
}

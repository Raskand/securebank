import { http, HttpResponse } from 'msw';
import { describe, expect, it } from 'vitest';
import { IbanSchema } from '../domain/iban';
import { HttpAccountService } from '../services/accounts/AccountService';
import { InMemoryTokenStore } from '../services/auth/TokenStore';
import { ApiError } from '../services/http/errors';
import { FetchHttpClient } from '../services/http/FetchHttpClient';
import { authHeaderInterceptor } from '../services/http/interceptors';
import { IBANS } from './data';
import { mockAuth } from './handlers';
import { server } from './node';

/** Gerçek HTTP katmanı (FetchHttpClient + zod) ↔ MSW sahte backend entegrasyonu. */
function accounts() {
  const http = new FetchHttpClient({
    baseUrl: 'http://localhost/api',
    interceptors: [authHeaderInterceptor(new InMemoryTokenStore())],
  });
  return new HttpAccountService(http);
}

describe('MSW sahte backend', () => {
  it('hesapları sözleşmeye uygun döner', async () => {
    const list = await accounts().list();
    expect(list.map((a) => a.currency)).toEqual(['TRY', 'USD', 'EUR']);
  });

  it('işlemleri en yeniden eskiye döner', async () => {
    const list = await accounts().listTransactions(IbanSchema.parse(IBANS.TRY));
    expect(list.length).toBeGreaterThan(5);
    const dates = list.map((t) => t.createdAt);
    expect(dates).toEqual([...dates].sort().reverse());
  });

  it('olmayan hesap için 404 ProblemDetail', async () => {
    const error = await accounts()
      .getByIban(IbanSchema.parse('TR000000000000000000000000'))
      .catch((e: unknown) => e);
    expect(error).toBeInstanceOf(ApiError);
    expect(error).toMatchObject({ status: 404, problem: { code: 'ACCOUNT_NOT_FOUND' } });
    expect((error as ApiError).problem.detail).not.toContain('000000000000000000');
  });

  it('mockAuth.enforced açıkken token’sız istek 401 alır', async () => {
    mockAuth.enforced = true;
    const error = await accounts()
      .list()
      .catch((e: unknown) => e);
    expect(error).toMatchObject({ status: 401, problem: { code: 'UNAUTHORIZED' } });
  });

  it('server.use ile tek istek stub’lanabilir', async () => {
    server.use(http.get('*/api/accounts', () => HttpResponse.json([])));
    expect(await accounts().list()).toEqual([]);
  });
});

import { useMutation } from '@tanstack/react-query';
import { render, screen } from '@testing-library/react';
import userEvent from '@testing-library/user-event';
import { describe, expect, it } from 'vitest';
import { AppProviders } from '../../AppProviders';
import { ApiError } from '../../services/http/errors';
import { createTestContainer } from '../../test/renderRoute';
import { createQueryClient } from '../lib/queryClient';

function Trigger({ error, local = false }: { error: ApiError; local?: boolean }) {
  const mutation = useMutation({
    meta: local ? { errorHandling: 'local' } : {},
    mutationFn: () => Promise.reject(error),
  });
  return (
    <button
      type="button"
      onClick={() => {
        mutation.mutate();
      }}
    >
      Gönder
    </button>
  );
}

function renderTrigger(error: ApiError, local = false) {
  render(
    <AppProviders container={createTestContainer()} queryClient={createQueryClient()}>
      <Trigger error={error} local={local} />
    </AppProviders>,
  );
  return userEvent.setup();
}

describe('MutationErrorNotifier (Gün 8)', () => {
  it('başarısız mutasyon → Snackbar (409 ProblemDetail.detail)', async () => {
    const user = renderTrigger(
      new ApiError(409, { detail: 'Hesap başka bir işlemde güncellendi.' }),
    );

    await user.click(screen.getByRole('button', { name: 'Gönder' }));

    expect(await screen.findByRole('alert')).toHaveTextContent(
      'Hesap başka bir işlemde güncellendi.',
    );
  });

  it("meta.errorHandling='local' → merkezi bildirim yok", async () => {
    const user = renderTrigger(new ApiError(409, { detail: 'gösterilmemeli' }), true);

    await user.click(screen.getByRole('button', { name: 'Gönder' }));

    await new Promise((r) => setTimeout(r, 50));
    expect(screen.queryByRole('alert')).not.toBeInTheDocument();
  });
});

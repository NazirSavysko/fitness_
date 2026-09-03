import { QueryClient } from '@tanstack/react-query';
import { ApiError } from '@/shared/api';

/**
 * One query client for the application.
 *
 * The retry rule is the part that matters: **a rejected request is not retried.** A 404 is not
 * going to become a 200, and a 403 retried three times is three audit entries. Only the failures
 * that could plausibly change on their own — a 5xx, a rate limit, a lost connection — are worth a
 * second attempt.
 */
export function createQueryClient(): QueryClient {
  return new QueryClient({
    defaultOptions: {
      queries: {
        staleTime: 30_000,
        retry: (attempt, error) => attempt < 2 && isWorthRetrying(error),
        refetchOnWindowFocus: false,
      },
      mutations: {
        // Never. A mutation retried after an ambiguous failure can create a second of something.
        retry: false,
      },
    },
  });
}

function isWorthRetrying(error: unknown): boolean {
  if (error instanceof ApiError) {
    return error.retryable;
  }
  // A network failure, an aborted fetch, anything unrecognised: one more attempt is cheap.
  return true;
}

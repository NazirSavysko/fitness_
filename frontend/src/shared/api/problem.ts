import { isErrorCode, type ErrorCode } from './error-codes';

/**
 * A failure from the server, reduced to the things a client may act on.
 *
 * The server answers RFC 9457 problem documents with a `code` property (`ApiProblemFactory`).
 * docs/24 §24.8: **branch on the code, never on the text.** The text is written for a person, is
 * translated, and gets rewritten; a `if (message.includes('not found'))` is a bug waiting for a
 * copy edit.
 */

export interface ValidationViolation {
  readonly field: string;
  readonly rejectedValue?: unknown;
  readonly code: string;
  readonly message: string;
}

export class ApiError extends Error {
  readonly status: number;
  readonly code: ErrorCode | 'UNKNOWN';
  readonly violations: readonly ValidationViolation[];
  readonly requestId: string | undefined;

  constructor(init: {
    status: number;
    code: ErrorCode | 'UNKNOWN';
    detail: string;
    violations?: readonly ValidationViolation[];
    requestId?: string | undefined;
  }) {
    super(init.detail);
    this.name = 'ApiError';
    this.status = init.status;
    this.code = init.code;
    this.violations = init.violations ?? [];
    this.requestId = init.requestId;
  }

  is(...codes: readonly ErrorCode[]): boolean {
    return codes.some((code) => code === this.code);
  }

  /** Retrying this exact request could plausibly succeed. */
  get retryable(): boolean {
    return this.status >= 500 || this.status === 429;
  }
}

/**
 * The request never reached the server, or the answer never came back.
 *
 * Kept apart from {@link ApiError} because the two need different words on screen and different
 * behaviour: an offline request is worth queuing, a rejected one is not.
 */
export class NetworkError extends Error {
  constructor(cause?: unknown) {
    super('The request could not be sent');
    this.name = 'NetworkError';
    this.cause = cause;
  }
}

/**
 * Turns a failed response into an {@link ApiError}.
 *
 * Tolerant on purpose. A 502 from a proxy in front of the application is HTML, not a problem
 * document, and a client that throws while parsing an error turns a bad gateway into a blank
 * screen with a stack trace in the console.
 */
export async function toApiError(response: Response): Promise<ApiError> {
  const body: unknown = await response
    .clone()
    .json()
    .catch(() => null);

  const problem = isRecord(body) ? body : {};
  const code = isErrorCode(problem['code']) ? problem['code'] : 'UNKNOWN';

  return new ApiError({
    status: response.status,
    code,
    detail: typeof problem['detail'] === 'string' ? problem['detail'] : response.statusText,
    violations: readViolations(problem['violations']),
    requestId:
      typeof problem['requestId'] === 'string'
        ? problem['requestId']
        : (response.headers.get('X-Request-ID') ?? undefined),
  });
}

function readViolations(value: unknown): readonly ValidationViolation[] {
  if (!Array.isArray(value)) {
    return [];
  }
  return value.filter(isRecord).map((raw) => ({
    field: typeof raw['field'] === 'string' ? raw['field'] : '',
    rejectedValue: raw['rejectedValue'],
    code: typeof raw['code'] === 'string' ? raw['code'] : 'INVALID',
    message: typeof raw['message'] === 'string' ? raw['message'] : '',
  }));
}

function isRecord(value: unknown): value is Record<string, unknown> {
  return typeof value === 'object' && value !== null;
}

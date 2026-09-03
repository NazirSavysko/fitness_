import { describe, expect, it } from 'vitest';
import { ApiError, toApiError } from './problem';

function problemResponse(status: number, body: unknown): Response {
  return new Response(JSON.stringify(body), {
    status,
    headers: { 'Content-Type': 'application/problem+json' },
  });
}

/** docs/24 §24.8: the client branches on the code and never on the message. */
describe('reading a problem document', () => {
  it('carries the machine code through', async () => {
    const error = await toApiError(
      problemResponse(404, { code: 'CLIENT_NOT_VISIBLE', detail: 'No such client' }),
    );

    expect(error.code).toBe('CLIENT_NOT_VISIBLE');
    expect(error.is('CLIENT_NOT_VISIBLE')).toBe(true);
    expect(error.is('ACCESS_DENIED')).toBe(false);
  });

  /**
   * A code the client has never heard of is a server that has moved ahead of this build. It must
   * not be mistaken for a code the client does know, so it becomes UNKNOWN and the caller falls
   * back to its general handling.
   */
  it('does not invent a code it does not recognise', async () => {
    const error = await toApiError(problemResponse(400, { code: 'SOMETHING_NEW', detail: 'hm' }));
    expect(error.code).toBe('UNKNOWN');
  });

  /**
   * A 502 from a proxy is HTML. Throwing while parsing an error turns a bad gateway into a blank
   * page and a stack trace.
   */
  it('survives an error body that is not a problem document', async () => {
    const error = await toApiError(new Response('<html>bad gateway</html>', { status: 502 }));
    expect(error.code).toBe('UNKNOWN');
    expect(error.status).toBe(502);
    expect(error.retryable).toBe(true);
  });

  it('collects field violations', async () => {
    const error = await toApiError(
      problemResponse(400, {
        code: 'VALIDATION_FAILED',
        detail: 'One or more request fields are invalid.',
        violations: [{ field: 'email', code: 'ValidEmail', message: 'must be an email' }],
      }),
    );

    expect(error.violations).toHaveLength(1);
    expect(error.violations[0]?.field).toBe('email');
  });

  it('knows what is worth retrying', () => {
    const server = new ApiError({ status: 503, code: 'INTERNAL_ERROR', detail: '' });
    const refused = new ApiError({ status: 403, code: 'ACCESS_DENIED', detail: '' });
    expect(server.retryable).toBe(true);
    expect(refused.retryable).toBe(false);
  });
});

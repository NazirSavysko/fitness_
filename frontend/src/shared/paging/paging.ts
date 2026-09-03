/**
 * The one page envelope, and the one way to ask for a page.
 *
 * docs/24 §24.4 item 12: every list in every module answers in this shape —
 * `{ items, page, size, totalElements, totalPages, hasNext }` — and takes `page` (from zero) and
 * `size`. Offset, not cursor, because none of these lists is an infinite feed and a cursor would
 * be a second implementation on the client for a problem this product does not have.
 *
 * The one exception is chat history, which reads backwards from the newest message and grows while
 * being read (docs/50 §4). It gets a cursor and nothing else does.
 */

export interface Page<T> {
  readonly items: readonly T[];
  readonly page: number;
  readonly size: number;
  readonly totalElements: number;
  readonly totalPages: number;
  readonly hasNext: boolean;
}

export interface PageRequest {
  readonly page: number;
  readonly size: number;
}

export const DEFAULT_PAGE_SIZE = 20;

export function firstPage(size: number = DEFAULT_PAGE_SIZE): PageRequest {
  return { page: 0, size };
}

/** Query parameters for a page request, ready to hand to the API client. */
export function pageQuery(request: PageRequest): Record<string, string> {
  return { page: String(request.page), size: String(request.size) };
}

/** An empty page, for a list whose request has not answered yet. */
export function emptyPage<T>(size: number = DEFAULT_PAGE_SIZE): Page<T> {
  return { items: [], page: 0, size, totalElements: 0, totalPages: 0, hasNext: false };
}

/**
 * Whether this page is the last one.
 *
 * Reads `hasNext` rather than comparing `page` with `totalPages`, because the server already knows
 * and the comparison is the kind of off-by-one that only shows up on an exact multiple of the page
 * size.
 */
export function isLastPage(page: Page<unknown>): boolean {
  return !page.hasNext;
}

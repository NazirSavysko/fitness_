import { useCallback, useState } from 'react';
import { DEFAULT_PAGE_SIZE, type PageRequest } from './paging';

/**
 * Where a list currently is. One hook for every list in the application.
 *
 * Holds only the request, never the data — the data belongs to TanStack Query, and a copy of it
 * here would be a second cache that goes stale in its own way.
 */
export interface Pagination {
  readonly request: PageRequest;
  readonly goTo: (page: number) => void;
  readonly next: () => void;
  readonly previous: () => void;
  /** Back to the first page. Call it when a filter changes: page 7 of a new filter means nothing. */
  readonly reset: () => void;
  readonly setSize: (size: number) => void;
}

export function usePagination(size: number = DEFAULT_PAGE_SIZE): Pagination {
  const [request, setRequest] = useState<PageRequest>({ page: 0, size });

  const goTo = useCallback((page: number) => {
    setRequest((current) => ({ ...current, page: Math.max(0, page) }));
  }, []);

  return {
    request,
    goTo,
    next: useCallback(() => {
      setRequest((current) => ({ ...current, page: current.page + 1 }));
    }, []),
    previous: useCallback(() => {
      setRequest((current) => ({ ...current, page: Math.max(0, current.page - 1) }));
    }, []),
    reset: useCallback(() => {
      setRequest((current) => ({ ...current, page: 0 }));
    }, []),
    setSize: useCallback((next: number) => {
      setRequest({ page: 0, size: next });
    }, []),
  };
}

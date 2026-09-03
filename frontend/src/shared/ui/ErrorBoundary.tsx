import { Component, type ErrorInfo, type ReactNode } from 'react';
import { ApiError, NetworkError } from '@/shared/api';
import { translate, type Language } from '@/shared/i18n';
import { Button } from './Button';

/**
 * The last line of defence: a thrown render error becomes a message instead of a blank page.
 *
 * docs/24 §24.4 item 5. It is a class because React offers no hook for this — `componentDidCatch`
 * has no equivalent, and that is not likely to change.
 *
 * The language comes in as a prop rather than from the context, because the thing that just threw
 * may well have been the provider.
 */

interface Props {
  readonly language: Language;
  readonly children: ReactNode;
}

interface State {
  readonly error: Error | null;
}

export class ErrorBoundary extends Component<Props, State> {
  override state: State = { error: null };

  static getDerivedStateFromError(error: Error): State {
    return { error };
  }

  override componentDidCatch(error: Error, info: ErrorInfo): void {
    // The console is the only reporting this application has; when there is a real error tracker,
    // this is the one place that has to change.
    console.error('Unhandled error in render', error, info.componentStack);
  }

  private readonly retry = (): void => {
    this.setState({ error: null });
  };

  override render(): ReactNode {
    const { error } = this.state;
    if (error === null) {
      return this.props.children;
    }

    const t = (key: Parameters<typeof translate>[1]): string => translate(this.props.language, key);

    return (
      <div className="flex min-h-screen items-center justify-center bg-surface p-6">
        <div className="w-full max-w-md space-y-4 rounded-xl border border-line bg-raised p-6">
          <h1 className="text-lg font-semibold text-ink">{t('error.title')}</h1>
          <p className="text-sm text-muted">{describe(error, this.props.language)}</p>
          <Button onClick={this.retry}>{t('error.retry')}</Button>
        </div>
      </div>
    );
  }
}

function describe(error: Error, language: Language): string {
  if (error instanceof NetworkError) {
    return translate(language, 'error.offline');
  }
  if (error instanceof ApiError) {
    return error.message;
  }
  return translate(language, 'error.unexpected');
}

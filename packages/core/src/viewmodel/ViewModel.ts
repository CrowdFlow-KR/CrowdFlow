import { ApiError } from '../model/http';

type Listener = () => void;

/**
 * Base of every view model (MVVM): it owns the state of one screen, exposes commands and
 * notifies the view when the state changes. It knows nothing about React, so it is tested
 * with plain unit tests; React subscribes to it through useSyncExternalStore.
 */
export abstract class ViewModel<S extends object> {
  private listeners = new Set<Listener>();

  protected constructor(private state: S) {}

  readonly getState = (): S => this.state;

  readonly subscribe = (listener: Listener): (() => void) => {
    this.listeners.add(listener);
    return () => this.listeners.delete(listener);
  };

  protected setState(changes: Partial<S>): void {
    this.state = { ...this.state, ...changes };
    this.listeners.forEach((listener) => listener());
  }
}

export function messageOf(error: unknown): string {
  if (error instanceof ApiError) {
    if (error.status === 403) return 'Your role does not allow this action.';
    return error.message;
  }
  return error instanceof Error ? error.message : 'Unexpected error';
}

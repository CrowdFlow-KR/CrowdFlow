import { useEffect, useMemo, useSyncExternalStore } from 'react';
import type { ViewModel } from '@crowdflow/core';

/** Binds a view to its view model: the component re-renders whenever the state changes. */
export function useViewModel<S extends object>(viewModel: ViewModel<S>): S {
  return useSyncExternalStore(viewModel.subscribe, viewModel.getState, viewModel.getState);
}

/** One view model per screen (new one when `key` changes, e.g. another venue id), loaded on mount. */
export function useScreen<V extends { load(): Promise<void> }>(create: () => V, key: string): V {
  // eslint-disable-next-line react-hooks/exhaustive-deps
  const viewModel = useMemo(create, [key]);
  useEffect(() => {
    void viewModel.load();
  }, [viewModel]);
  return viewModel;
}

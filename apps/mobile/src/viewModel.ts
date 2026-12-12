import { createContext, useContext, useEffect, useMemo, useSyncExternalStore } from 'react';
import type { Services, ViewModel } from '@crowdflow/core';

/** Same binding as the web views: the screen re-renders whenever its view model changes. */
export function useViewModel<S extends object>(viewModel: ViewModel<S>): S {
  return useSyncExternalStore(viewModel.subscribe, viewModel.getState, viewModel.getState);
}

/** One view model per screen instance (new one when `key` changes), loaded on mount. */
export function useScreen<V extends { load(): Promise<void> }>(create: () => V, key: string): V {
  // eslint-disable-next-line react-hooks/exhaustive-deps
  const viewModel = useMemo(create, [key]);
  useEffect(() => {
    void viewModel.load();
  }, [viewModel]);
  return viewModel;
}

export const ServicesContext = createContext<Services | null>(null);

export function useServices(): Services {
  const services = useContext(ServicesContext);
  if (!services) throw new Error('useServices must be used inside <ServicesContext.Provider>');
  return services;
}

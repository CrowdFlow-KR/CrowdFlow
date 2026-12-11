import { useEffect, type ReactNode } from 'react';
import { BrowserRouter, HashRouter, MemoryRouter, Navigate, Route, Routes } from 'react-router-dom';
import type { Services } from '@crowdflow/core';
import { ServicesProvider, useServices } from './ServicesContext';
import { useViewModel } from './useViewModel';
import { AppShell } from './components/AppShell';
import { LoginView } from './views/LoginView';
import { VenueListView } from './views/VenueListView';
import { VenueDetailView } from './views/VenueDetailView';
import { UsersView } from './views/UsersView';

export type RouterKind = 'browser' | 'hash' | 'memory';

export interface CrowdFlowAppProps {
  services: Services;
  /** browser on the web; hash in Electron and Capacitor, which load files, not a server. */
  router?: RouterKind;
  initialPath?: string;
}

/** The whole UI. web, desktop and mobile render this same component with their own services. */
export function CrowdFlowApp({ services, router = 'browser', initialPath = '/' }: CrowdFlowAppProps) {
  return (
    <ServicesProvider services={services}>
      <Router kind={router} initialPath={initialPath}>
        <AppRoutes />
      </Router>
    </ServicesProvider>
  );
}

const future = { v7_startTransition: true, v7_relativeSplatPath: true } as const;

function Router({ kind, initialPath, children }: { kind: RouterKind; initialPath: string; children: ReactNode }) {
  if (kind === 'hash') return <HashRouter future={future}>{children}</HashRouter>;
  if (kind === 'memory') return <MemoryRouter initialEntries={[initialPath]} future={future}>{children}</MemoryRouter>;
  return <BrowserRouter future={future}>{children}</BrowserRouter>;
}

function AppRoutes() {
  const { sessionViewModel } = useServices();
  const { status, notice } = useViewModel(sessionViewModel);

  useEffect(() => {
    void sessionViewModel.start();
  }, [sessionViewModel]);

  if (status === 'loading') {
    return <p className="splash">Loading CrowdFlow…</p>;
  }
  if (status === 'signedOut') {
    return <LoginView notice={notice} />;
  }
  return (
    <Routes>
      <Route element={<AppShell />}>
        <Route path="/venues" element={<VenueListView />} />
        <Route path="/venues/:venueId" element={<VenueDetailView />} />
        {sessionViewModel.canManageUsers && <Route path="/users" element={<UsersView />} />}
        <Route path="*" element={<Navigate to="/venues" replace />} />
      </Route>
    </Routes>
  );
}

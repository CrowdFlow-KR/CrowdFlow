import { NavLink, Outlet } from 'react-router-dom';
import { ROLE_LABELS } from '@crowdflow/core';
import { useServices } from '../ServicesContext';
import { useViewModel } from '../useViewModel';

/** Header and navigation. Items a role cannot use are not shown (the API also refuses them). */
export function AppShell() {
  const { sessionViewModel } = useServices();
  const { user } = useViewModel(sessionViewModel);

  return (
    <div className="shell">
      <header className="shell__header">
        <div className="brand">
          <span className="brand__mark" aria-hidden="true" />
          CrowdFlow
        </div>
        <nav className="shell__nav" aria-label="Main">
          <NavLink to="/venues">Venues</NavLink>
          {sessionViewModel.canManageUsers && <NavLink to="/users">Users</NavLink>}
        </nav>
        <div className="shell__user">
          <span className="shell__user-name">
            {user?.name}
            <small>{user?.roles.map((role) => ROLE_LABELS[role]).join(', ')}</small>
          </span>
          <button className="button button--ghost" type="button" onClick={() => void sessionViewModel.logout()}>
            Sign out
          </button>
        </div>
      </header>
      <main className="shell__main">
        <Outlet />
      </main>
    </div>
  );
}

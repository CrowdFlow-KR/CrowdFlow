import { useState, type FormEvent } from 'react';
import { ROLES, ROLE_LABELS, UserAdminViewModel, type Role } from '@crowdflow/core';
import { useServices } from '../ServicesContext';
import { useScreen, useViewModel } from '../useViewModel';
import { EmptyState, ErrorBanner, Field } from '../components/common';

export function UsersView() {
  const { users, sessionViewModel } = useServices();
  const currentUserId = sessionViewModel.getState().user?.id ?? '';
  const vm = useScreen(() => new UserAdminViewModel(users, currentUserId), currentUserId);
  const state = useViewModel(vm);

  const toggleRole = (roles: Role[], role: Role) =>
    roles.includes(role) ? roles.filter((r) => r !== role) : [...roles, role];

  return (
    <section className="page">
      <header className="page__header">
        <h1>Users</h1>
        <p>Accounts and roles. A disabled user is signed out everywhere at once.</p>
      </header>
      <ErrorBanner message={state.error} />
      <div className="split">
        <div className="card">
          {state.users.length === 0 ? (
            <EmptyState>{state.loading ? 'Loading users…' : 'No users.'}</EmptyState>
          ) : (
            <div className="table-wrap">
              <table>
                <thead>
                  <tr>
                    <th>User</th>
                    {ROLES.map((role) => (
                      <th key={role}>{ROLE_LABELS[role]}</th>
                    ))}
                    <th>Status</th>
                  </tr>
                </thead>
                <tbody>
                  {state.users.map((user) => {
                    const self = vm.isSelf(user.id);
                    return (
                      <tr key={user.id} className={user.active ? undefined : 'row--muted'}>
                        <td>
                          <strong>{user.fullName}</strong>
                          <br />
                          <small>{user.email}</small>
                        </td>
                        {ROLES.map((role) => (
                          <td key={role}>
                            <input
                              type="checkbox"
                              aria-label={`${ROLE_LABELS[role]} for ${user.email}`}
                              checked={user.roles.includes(role)}
                              disabled={state.saving || (self && role === 'SUPER_ADMIN')}
                              onChange={() => void vm.setRoles(user.id, toggleRole(user.roles, role))}
                            />
                          </td>
                        ))}
                        <td>
                          {self ? (
                            <span className="pill">You</span>
                          ) : (
                            <button
                              type="button"
                              className={`button button--ghost${user.active ? ' button--danger' : ''}`}
                              disabled={state.saving}
                              onClick={() => void vm.setActive(user.id, !user.active)}
                            >
                              {user.active ? 'Disable' : 'Enable'}
                            </button>
                          )}
                        </td>
                      </tr>
                    );
                  })}
                </tbody>
              </table>
            </div>
          )}
        </div>
        <NewUserForm vm={vm} saving={state.saving} />
      </div>
    </section>
  );
}

function NewUserForm({ vm, saving }: { vm: UserAdminViewModel; saving: boolean }) {
  const [email, setEmail] = useState('');
  const [fullName, setFullName] = useState('');
  const [password, setPassword] = useState('');
  const [roles, setRoles] = useState<Role[]>(['EMERGENCY_OPERATOR']);

  const submit = async (event: FormEvent) => {
    event.preventDefault();
    if (await vm.create({ email, fullName, password, roles })) {
      setEmail('');
      setFullName('');
      setPassword('');
      setRoles(['EMERGENCY_OPERATOR']);
    }
  };

  return (
    <form className="card form" onSubmit={submit} noValidate aria-label="New user">
      <h2>New user</h2>
      <Field label="Full name">
        <input value={fullName} onChange={(e) => setFullName(e.target.value)} />
      </Field>
      <Field label="Email">
        <input type="email" value={email} onChange={(e) => setEmail(e.target.value)} />
      </Field>
      <Field label="Temporary password" hint="At least 8 characters">
        <input type="password" autoComplete="new-password" value={password} onChange={(e) => setPassword(e.target.value)} />
      </Field>
      <fieldset className="checks">
        <legend>Roles</legend>
        {ROLES.map((role) => (
          <label key={role}>
            <input
              type="checkbox"
              checked={roles.includes(role)}
              onChange={() => setRoles(roles.includes(role) ? roles.filter((r) => r !== role) : [...roles, role])}
            />
            {ROLE_LABELS[role]}
          </label>
        ))}
      </fieldset>
      <button className="button button--primary" type="submit" disabled={saving}>
        Create user
      </button>
    </form>
  );
}

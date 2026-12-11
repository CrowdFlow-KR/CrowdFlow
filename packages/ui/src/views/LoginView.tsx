import { useMemo, type FormEvent } from 'react';
import { LoginViewModel } from '@crowdflow/core';
import { useServices } from '../ServicesContext';
import { useViewModel } from '../useViewModel';
import { ErrorBanner, Field } from '../components/common';

export function LoginView({ notice }: { notice: string | null }) {
  const { session, sessionViewModel } = useServices();
  const vm = useMemo(() => new LoginViewModel(session, (user) => sessionViewModel.signedIn(user)), [session, sessionViewModel]);
  const state = useViewModel(vm);

  const submit = (event: FormEvent) => {
    event.preventDefault();
    void vm.submit();
  };

  return (
    <main className="login">
      <form className="login__card" onSubmit={submit} noValidate>
        <div className="brand brand--large">
          <span className="brand__mark" aria-hidden="true" />
          CrowdFlow
        </div>
        <p className="login__lead">Sign in to manage venues and monitor crowds.</p>
        {notice && !state.error && <p className="banner">{notice}</p>}
        <ErrorBanner message={state.error} />
        <Field label="Email">
          <input
            type="email"
            autoComplete="username"
            value={state.email}
            onChange={(e) => vm.setEmail(e.target.value)}
            autoFocus
          />
        </Field>
        <Field label="Password">
          <input
            type="password"
            autoComplete="current-password"
            value={state.password}
            onChange={(e) => vm.setPassword(e.target.value)}
          />
        </Field>
        <button className="button button--primary button--block" type="submit" disabled={!vm.canSubmit}>
          {state.submitting ? 'Signing in…' : 'Sign in'}
        </button>
      </form>
    </main>
  );
}

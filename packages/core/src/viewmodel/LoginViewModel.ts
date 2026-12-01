import { ApiError } from '../model/http';
import type { SessionService } from '../model/session';
import type { CurrentUser } from '../model/types';
import { ViewModel, messageOf } from './ViewModel';

export interface LoginState {
  email: string;
  password: string;
  submitting: boolean;
  error: string | null;
}

export class LoginViewModel extends ViewModel<LoginState> {
  constructor(
    private readonly session: SessionService,
    private readonly onSignedIn: (user: CurrentUser) => void,
  ) {
    super({ email: '', password: '', submitting: false, error: null });
  }

  setEmail(email: string): void {
    this.setState({ email, error: null });
  }

  setPassword(password: string): void {
    this.setState({ password, error: null });
  }

  get canSubmit(): boolean {
    const { email, password, submitting } = this.getState();
    return !submitting && email.trim() !== '' && password !== '';
  }

  async submit(): Promise<void> {
    if (!this.canSubmit) return;
    const { email, password } = this.getState();
    this.setState({ submitting: true, error: null });
    try {
      const user = await this.session.login(email.trim(), password);
      this.setState({ submitting: false, password: '' });
      this.onSignedIn(user);
    } catch (error) {
      const message =
        error instanceof ApiError && error.isUnauthorized ? 'Wrong email or password.' : messageOf(error);
      this.setState({ submitting: false, error: message });
    }
  }
}

import type { UserRepository } from '../model/repositories';
import type { NewUser, Role, User, UserChanges } from '../model/types';
import { ViewModel, messageOf } from './ViewModel';

export interface UserAdminState {
  users: User[];
  loading: boolean;
  saving: boolean;
  error: string | null;
}

/** User management for the Super Admin (RF-03, RF-04). */
export class UserAdminViewModel extends ViewModel<UserAdminState> {
  constructor(
    private readonly users: UserRepository,
    private readonly currentUserId: string,
  ) {
    super({ users: [], loading: false, saving: false, error: null });
  }

  async load(): Promise<void> {
    this.setState({ loading: true, error: null });
    try {
      const users = await this.users.list();
      this.setState({ users: sortByEmail(users), loading: false });
    } catch (error) {
      this.setState({ loading: false, error: messageOf(error) });
    }
  }

  async create(input: NewUser): Promise<boolean> {
    const problem = validateNewUser(input);
    if (problem) {
      this.setState({ error: problem });
      return false;
    }
    return this.run(async () => {
      const user = await this.users.create({ ...input, email: input.email.trim(), fullName: input.fullName.trim() });
      this.setState({ users: sortByEmail([...this.getState().users, user]) });
    });
  }

  /** The API refuses (422) when a Super Admin disables themselves; the view hides that option. */
  isSelf(userId: string): boolean {
    return userId === this.currentUserId;
  }

  setActive(userId: string, active: boolean): Promise<boolean> {
    return this.change(userId, { active });
  }

  setRoles(userId: string, roles: Role[]): Promise<boolean> {
    if (roles.length === 0) {
      this.setState({ error: 'A user needs at least one role.' });
      return Promise.resolve(false);
    }
    return this.change(userId, { roles });
  }

  private change(userId: string, changes: UserChanges): Promise<boolean> {
    return this.run(async () => {
      const updated = await this.users.update(userId, changes);
      this.setState({ users: this.getState().users.map((user) => (user.id === userId ? updated : user)) });
    });
  }

  private async run(action: () => Promise<void>): Promise<boolean> {
    this.setState({ saving: true, error: null });
    try {
      await action();
      this.setState({ saving: false });
      return true;
    } catch (error) {
      this.setState({ saving: false, error: messageOf(error) });
      return false;
    }
  }
}

export function validateNewUser(input: NewUser): string | null {
  if (!/^[^\s@]+@[^\s@]+\.[^\s@]+$/.test(input.email.trim())) return 'Enter a valid email.';
  if (!input.fullName.trim()) return 'Enter the full name.';
  if (input.password.length < 8) return 'The password needs at least 8 characters.';
  if (input.roles.length === 0) return 'Choose at least one role.';
  return null;
}

function sortByEmail(users: User[]): User[] {
  return [...users].sort((a, b) => a.email.localeCompare(b.email));
}

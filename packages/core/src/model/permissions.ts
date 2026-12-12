import type { Role } from './types';

// Same rules as the backend (ADR-10). The UI hides what a role cannot do; the API still enforces it.

export function canManageUsers(roles: readonly Role[]): boolean {
  return roles.includes('SUPER_ADMIN');
}

export function canConfigureVenues(roles: readonly Role[]): boolean {
  return roles.includes('SUPER_ADMIN') || roles.includes('VENUE_ADMIN');
}

export const ROLE_LABELS: Record<Role, string> = {
  SUPER_ADMIN: 'Super Admin',
  VENUE_ADMIN: 'Venue Administrator',
  EMERGENCY_OPERATOR: 'Emergency Operator',
};

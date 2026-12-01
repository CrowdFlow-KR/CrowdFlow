// Shapes returned by the auth and venue services (see services/*/README.md).

export type Role = 'SUPER_ADMIN' | 'VENUE_ADMIN' | 'EMERGENCY_OPERATOR';

export const ROLES: readonly Role[] = ['SUPER_ADMIN', 'VENUE_ADMIN', 'EMERGENCY_OPERATOR'];

export interface Tokens {
  accessToken: string;
  tokenType: string;
  expiresIn: number;
  refreshToken: string;
  refreshExpiresIn: number;
}

export interface CurrentUser {
  id: string;
  email: string;
  name: string;
  roles: Role[];
}

export interface User {
  id: string;
  email: string;
  fullName: string;
  roles: Role[];
  active: boolean;
  createdAt: string;
}

export interface NewUser {
  email: string;
  password: string;
  fullName: string;
  roles: Role[];
}

export interface UserChanges {
  fullName?: string;
  roles?: Role[];
  active?: boolean;
}

export interface Venue {
  id: string;
  name: string;
  address: string | null;
  capacity: number;
  createdAt: string;
}

export interface NewVenue {
  name: string;
  address: string;
  capacity: number;
}

export interface Zone {
  id: string;
  venueId: string;
  name: string;
  capacity: number;
  areaSquareMeters: number;
  alertThresholdPercent: number;
  alertOccupancy: number;
  maxDensity: number;
}

export interface NewZone {
  name: string;
  capacity: number;
  areaSquareMeters: number;
  alertThresholdPercent: number;
}

export interface Exit {
  id: string;
  venueId: string;
  zoneId: string;
  name: string;
  capacityPerMinute: number;
}

export interface NewExit {
  zoneId: string;
  name: string;
  capacityPerMinute: number;
}

export interface Connection {
  id: string;
  venueId: string;
  fromZoneId: string;
  toZoneId: string;
  distanceMeters: number;
  widthMeters: number;
}

export interface NewConnection {
  fromZoneId: string;
  toZoneId: string;
  distanceMeters: number;
  widthMeters: number;
}

export interface RouteCheck {
  valid: boolean;
  zonesWithoutExit: string[];
}

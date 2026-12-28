import { request } from './http';
import type { DriverDashboard } from '../types/avis';

export const dashboardService = {
  getDriverDashboard: (driverId: string) =>
    request<DriverDashboard>('GET', `/drivers/${encodeURIComponent(driverId)}/dashboard`),
};

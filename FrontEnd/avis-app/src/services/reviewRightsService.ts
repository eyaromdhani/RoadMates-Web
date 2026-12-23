import { request } from './http';
import type {
  MaintenanceResult,
  ReviewRight,
  ReviewRightRequest,
  RightStatus,
} from '../types/avis';

const BASE = '/review-rights';

export const reviewRightsService = {
  create: (payload: ReviewRightRequest) =>
    request<ReviewRight>('POST', BASE, { body: payload }),

  createFromBooking: (bookingId: string) =>
    request<ReviewRight[]>('POST', `${BASE}/from-booking/${encodeURIComponent(bookingId)}`),

  getAll: (page = 0, size = 50) =>
    request<ReviewRight[]>('GET', BASE, { params: { page, size } }),

  getById: (id: string) =>
    request<ReviewRight>('GET', `${BASE}/${encodeURIComponent(id)}`),

  getByReviewer: (reviewerId: string) =>
    request<ReviewRight[]>('GET', `${BASE}/reviewer/${encodeURIComponent(reviewerId)}`),

  getByStatus: (status: RightStatus) =>
    request<ReviewRight[]>('GET', `${BASE}/status/${encodeURIComponent(status)}`),

  updateStatus: (id: string, status: RightStatus) =>
    request<ReviewRight>('PATCH', `${BASE}/${encodeURIComponent(id)}/status`, {
      params: { status },
    }),

  remove: (id: string) =>
    request<void>('DELETE', `${BASE}/${encodeURIComponent(id)}`),

  runMaintenance: () =>
    request<MaintenanceResult>('POST', `${BASE}/maintenance/run`),
};

import { request } from './http';
import type { Review, ReviewRequest, ReviewUpdateRequest } from '../types/avis';

const BASE = '/reviews';

export const reviewsService = {
  create: (payload: ReviewRequest) =>
    request<Review>('POST', BASE, { body: payload }),

  getAll: (page = 0, size = 50) =>
    request<Review[]>('GET', BASE, { params: { page, size } }),

  getById: (id: string) =>
    request<Review>('GET', `${BASE}/${encodeURIComponent(id)}`),

  getByReviewee: (revieweeId: string) =>
    request<Review[]>('GET', `${BASE}/reviewee/${encodeURIComponent(revieweeId)}`),

  getByReviewer: (reviewerId: string) =>
    request<Review[]>('GET', `${BASE}/reviewer/${encodeURIComponent(reviewerId)}`),

  getByRide: (rideId: string) =>
    request<Review[]>('GET', `${BASE}/ride/${encodeURIComponent(rideId)}`),

  update: (id: string, payload: ReviewUpdateRequest) =>
    request<Review>('PUT', `${BASE}/${encodeURIComponent(id)}`, { body: payload }),

  getReported: () =>
    request<Review[]>('GET', `${BASE}/reported`),

  report: (id: string, userId: string, reason: string) =>
    request<Review>('POST', `${BASE}/${encodeURIComponent(id)}/report`, {
      userId,
      body: { reason },
    }),

  resolveReport: (id: string, approve: boolean) =>
    request<Review>('POST', `${BASE}/${encodeURIComponent(id)}/resolve-report`, {
      params: { approve },
    }),

  remove: (id: string) =>
    request<void>('DELETE', `${BASE}/${encodeURIComponent(id)}`),
};

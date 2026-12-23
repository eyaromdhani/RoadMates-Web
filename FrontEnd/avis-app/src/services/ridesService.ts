import { request } from './http';
import type {
  RankedRide,
  RideReliability,
  RideReminderSummary,
  RideReviewClosure,
} from '../types/avis';

export interface SearchRankedRidesParams {
  departure: string;
  arrival: string;
  seats?: number;
  minScore?: number;
}

export const ridesService = {
  getReliability: (rideId: string) =>
    request<RideReliability>('GET', `/rides/${encodeURIComponent(rideId)}/reliability`),

  searchRanked: (params: SearchRankedRidesParams) =>
    request<RankedRide[]>('GET', '/rides/search', {
      params: {
        departure: params.departure,
        arrival: params.arrival,
        seats: params.seats ?? 1,
        minScore: params.minScore,
      },
    }),

  closeReviews: (rideId: string) =>
    request<RideReviewClosure>('POST', `/rides/${encodeURIComponent(rideId)}/close-reviews`),

  remindPending: (rideId: string) =>
    request<RideReminderSummary>('POST', `/rides/${encodeURIComponent(rideId)}/remind-pending-reviews`),
};

export type RightStatus = 'PENDING' | 'USED' | 'EXPIRED' | 'CANCELLED';

export type TrustLevel = 'NOUVEAU' | 'FIABLE' | 'MOYEN' | 'A_SURVEILLER';

export interface Review {
  id: string;
  rideId: string;
  reviewerId: string;
  revieweeId: string;
  rating: number;
  comment: string | null;
  createdAt: string;
  reported?: boolean;
  reportReason?: string | null;
  reportedAt?: string | null;
}

export interface ReviewRequest {
  rideId: string;
  reviewerId: string;
  revieweeId: string;
  rating: number;
  comment?: string;
}

export interface ReviewUpdateRequest {
  rating: number;
  comment?: string;
}

export interface ReviewRight {
  id: string;
  bookingId: string | null;
  rideId: string;
  reviewerId: string;
  revieweeId: string;
  status: RightStatus;
  createdAt: string;
  expiresAt: string | null;
  reminderSent: boolean;
}

export interface ReviewRightRequest {
  bookingId?: string;
  rideId: string;
  reviewerId: string;
  revieweeId: string;
  expiresAt?: string;
}

export interface TrustScore {
  userId: string;
  averageRating: number;
  rawAverageRating?: number;
  reviewCount: number;
  score: number;
  updatedAt: string;
}

export interface Vehicle {
  id: string;
  brand: string;
  model: string;
  color: string;
  plateNumber: string;
  seatsCount: number;
}

export interface RideReliability {
  rideId: string;
  fromCity: string;
  toCity: string;
  departure: string;
  rideStatus: string;
  driverId: string;
  vehicle: Vehicle | null;
  trustScore: number | null;
  averageRating: number | null;
  reviewCount: number;
  level: TrustLevel;
}

export interface RankedRide {
  rideId: string;
  driverId: string;
  departure: string;
  arrival: string;
  departAt: string;
  price: number;
  seatsLeft: number;
  vehicle: Vehicle | null;
  driverScore: number | null;
  reviewCount: number;
  level: TrustLevel;
}

export interface RideStats {
  rideId: string;
  fromCity: string;
  toCity: string;
  departure: string;
  seatsTotal: number;
  seatsBooked: number;
  fillRate: number;
  reviewCount: number;
  averageRating: number | null;
  flagged: boolean;
}

export interface DriverDashboard {
  driverId: string;
  trustScore: number | null;
  level: TrustLevel;
  totalRides: number;
  totalSeatsOffered: number;
  totalSeatsBooked: number;
  globalFillRate: number;
  totalReviews: number;
  rides: RideStats[];
}

export type MaintenanceResult = Record<string, number>;

export interface RideReviewClosure {
  rideId: string;
  rideStatus: string;
  rightsCreated: number;
  notificationsSent: number;
  rights: ReviewRight[];
}

export interface RideReminderSummary {
  rideId: string;
  pendingChecked: number;
  cancelledRights: number;
  remindedCount: number;
  failedNotifications: number;
}

export interface UserNotification {
  id: string;
  userId: string;
  type: string;
  title: string;
  content?: string;
  refId?: string;
  read: boolean;
  createdAt: string;
}

import { ApiError, request } from './http';
import type { TrustLevel, TrustScore } from '../types/avis';

export const trustScoreService = {
  async getByUserId(userId: string): Promise<TrustScore | null> {
    try {
      return await request<TrustScore>('GET', `/users/${encodeURIComponent(userId)}/trust-score`);
    } catch (err) {
      // Un 404 signifie simplement que l'utilisateur n'a pas encore reçu d'avis (état NOUVEAU)
      if (err instanceof ApiError && err.status === 404) {
        return null;
      }
      throw err;
    }
  },

  getAll: () => request<TrustScore[]>('GET', '/trust-scores'),

  recalculate: (userId: string) =>
    request<TrustScore>('POST', `/users/${encodeURIComponent(userId)}/trust-score/recalculate`),

  remove: (userId: string) =>
    request<void>('DELETE', `/users/${encodeURIComponent(userId)}/trust-score`),
};

export function computeTrustLevel(trustScore: TrustScore | null): TrustLevel {
  if (!trustScore || trustScore.reviewCount === 0) return 'NOUVEAU';
  if (trustScore.score >= 80) return 'FIABLE';
  if (trustScore.score >= 50) return 'MOYEN';
  return 'A_SURVEILLER';
}

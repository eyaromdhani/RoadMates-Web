// Tous les appels passent par le Gateway (8888) grâce au proxy Vite : /api/<service>/...
// Même principe que les fronts Reservation et Trajets : l'utilisateur est identifié par l'en-tête X-User-Id.
import keycloak from './keycloak.js';
const BASE = '/api';

async function request(method, path, { params, body, userId } = {}) {
  let url = BASE + path;
  if (params) {
    const qs = new URLSearchParams();
    Object.entries(params).forEach(([k, v]) => {
      if (v !== undefined && v !== null && v !== '') qs.set(k, v);
    });
    if ([...qs].length) url += `?${qs}`;
  }
    if (!keycloak.authenticated) {
        throw new Error('Utilisateur non authentifié');
    }

    try {
        await keycloak.updateToken(30);
    } catch {
        await keycloak.login();
        throw new Error('Session expirée');
    }

    if (!keycloak.token) {
        throw new Error('Token absent');
    }

    const headers = {
        Authorization: `Bearer ${keycloak.token}`,
        Accept: 'application/json'
    };
  if (body !== undefined) headers['Content-Type'] = 'application/json';
  if (userId !== undefined) headers['X-User-Id'] = String(userId);

  let res;
  try {
    res = await fetch(url, { method, headers, body: body !== undefined ? JSON.stringify(body) : undefined });
  } catch {
    throw new Error('Serveur injoignable');
  }
  const text = await res.text();
  let data = null;
  try { data = text ? JSON.parse(text) : null; } catch { data = text; }
  if (!res.ok) {
    // Fidélité répond en ProblemDetail (champ "detail") ; le Gateway en { message } ; Spring par défaut en { error }
    const msg = (data && typeof data === 'object' && (data.detail || data.message || data.error)) || `Erreur ${res.status}`;
    const err = new Error(msg);
    err.status = res.status;
    throw err;
  }
  return data;
}

const LOYALTY = '/fidelite/api/loyalty';

export const api = {
  // Compte fidélité
  account: (userId) => request('GET', `${LOYALTY}/accounts/user/${userId}`),
  createAccount: (userId) => request('POST', `${LOYALTY}/accounts`, { params: { userId } }),
  history: (userId) => request('GET', `${LOYALTY}/accounts/user/${userId}/history`),
  earnedBadges: (userId) => request('GET', `${LOYALTY}/accounts/user/${userId}/badges`),

  // Récompenses (catalogue) + échange de points : Fidélité vérifie le portefeuille chez Paiement
  rewards: () => request('GET', `${LOYALTY}/rewards`),
  createReward: (r) => request('POST', `${LOYALTY}/rewards`, { body: r }),
  updateReward: (id, r) => request('PUT', `${LOYALTY}/rewards/${id}`, { body: r }),
  deleteReward: (id) => request('DELETE', `${LOYALTY}/rewards/${id}`),
  redeem: (userId, rewardId) => request('POST', `${LOYALTY}/accounts/redeem`, { params: { userId, rewardId } }),

  // Badges (catalogue)
  badges: () => request('GET', `${LOYALTY}/badges`),
  createBadge: (b) => request('POST', `${LOYALTY}/badges`, { body: b }),
  updateBadge: (id, b) => request('PUT', `${LOYALTY}/badges/${id}`, { body: b }),
  deleteBadge: (id) => request('DELETE', `${LOYALTY}/badges/${id}`),

  // Trajets auxquels l'utilisateur a participé (alimenté par BookingConfirmed) + règlement des points
  participations: (userId) => request('GET', `${LOYALTY}/participants/user/${userId}`),
  settleRide: (rideId) => request('POST', `${LOYALTY}/rides/${rideId}/settle`),

  // Trajets : détail d'un trajet (ville, date, statut)
  ride: (rideId) => request('GET', `/trajets/api/rides/${rideId}`),

  // Avis : note de l'utilisateur (donne droit au bonus de réputation)
  trustScore: (userId) => request('GET', `/avis/users/${userId}/trust-score`),

  // Paiement : portefeuille crédité par l'échange de points
  wallet: (userId) => request('GET', '/paiement/wallets/me', { userId }),
  createWallet: (userId) =>
    request('POST', '/paiement/wallets', { body: { ownerId: String(userId), initialBalance: 0 } }),
};

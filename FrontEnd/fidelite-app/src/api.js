// Tous les appels passent par le Gateway (8888) grâce au proxy Vite : /api/<service>/...
// Même principe que les fronts Reservation et Trajets : l'utilisateur est identifié par l'en-tête X-User-Id.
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
  const headers = {};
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

  // Paiement : portefeuille, opérations interservices et alertes du voyageur.
  paymentHistory: (userId) => request('GET', '/paiement/payments', { userId }),
  paymentTransactions: (userId) => request('GET', '/paiement/transactions', { userId }),
  depositToWallet: (userId, amount, description) =>
    request('POST', '/paiement/wallets/me/deposit', { userId, body: { amount, description } }),
  payBookingEscrow: (userId, bookingId, stopCity) =>
    request('POST', '/paiement/payments/bookings/' + bookingId + '/escrow', { userId, body: { stopCity: stopCity || null } }),
  cancelBookingAndRefund: (userId, bookingId, reason) =>
    request('POST', '/paiement/payments/bookings/' + bookingId + '/cancel-refund', { userId, body: { cancelledByDriver: false, reason } }),
  settleRidePayment: (rideId) =>
    request('POST', '/paiement/payments/rides/' + rideId + '/settle'),
  paymentServiceRides: () => request('GET', '/trajets/api/rides'),
  paymentServiceBookings: () => request('GET', '/reservation/bookings'),
  paymentServiceVehicles: () => request('GET', '/trajets/api/rides/vehicles'),
  createPaymentVehicle: (vehicle) => request('POST', '/trajets/api/rides/vehicles', { body: vehicle }),
  createPaymentRide: (ride) => request('POST', '/trajets/api/rides', { body: ride }),
  createPaymentBooking: (rideId, passengerId, seats) => request('POST', '/reservation/bookings', { params: { rideId, passengerId, seats } }),
  startPaymentRide: (rideId) => request('POST', `/trajets/api/rides/${rideId}/start`, { userId: '00000001-0001-0001-0001-000000000001' }),
  completePaymentRide: (rideId) => request('POST', `/trajets/api/rides/${rideId}/complete`, { userId: '00000001-0001-0001-0001-000000000001' }),
  paymentServiceReviews: () => request('GET', '/avis/reviews'),
  paymentServiceIncidents: () => request('GET', '/incidents/incidents'),
  paymentServiceRewards: () => request('GET', '/fidelite/api/loyalty/rewards/active'),
  paymentNotifications: (userId) =>
    request('GET', '/notification/api/notifications/user/' + encodeURIComponent(userId)),
  markPaymentNotificationRead: (id) =>
    request('PATCH', '/notification/api/notifications/' + encodeURIComponent(id) + '/read'),
};

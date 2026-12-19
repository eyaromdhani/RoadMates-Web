// Tous les appels passent par le Gateway (8888) grâce au proxy Vite : /api/<service>/...
const BASE = '/api';

async function request(method, path, params, { body, userId } = {}) {
  const url = new URL(BASE + path, window.location.origin);
  if (params) {
    Object.entries(params).forEach(([k, v]) => {
      if (v !== undefined && v !== null && v !== '') url.searchParams.set(k, v);
    });
  }
  const headers = {};
  if (body !== undefined) headers['Content-Type'] = 'application/json';
  if (userId !== undefined) headers['X-User-Id'] = String(userId);
  const res = await fetch(url.pathname + url.search, {
    method, headers, body: body !== undefined ? JSON.stringify(body) : undefined,
  });
  const text = await res.text();
  let data = null;
  try { data = text ? JSON.parse(text) : null; } catch { data = text; }
  if (!res.ok) {
    const msg = (data && (data.message || data.error)) || `Erreur ${res.status}`;
    throw new Error(msg);
  }
  return data;
}

export const api = {
  // Trajets
  rides: (from, to) => request('GET', '/trajets/api/rides', { from, to }),

  // Avis : score de confiance du conducteur
  trustScore: (userId) => request('GET', `/avis/users/${userId}/trust-score`),

  // Reservation
  myBookings: (passengerId) => request('GET', `/reservation/bookings/passenger/${passengerId}`),
  book: (rideId, passengerId, seats) =>
    request('POST', '/reservation/bookings', { rideId, passengerId, seats }),
  joinWaitlist: (rideId, passengerId, seats) =>
    request('POST', '/reservation/bookings/waitlist', { rideId, passengerId, seats }),
  waitlistPosition: (id) => request('GET', `/reservation/bookings/${id}/waitlist-position`),
  confirm: (id) => request('POST', `/reservation/bookings/${id}/confirm`),
  cancel: (id) => request('POST', `/reservation/bookings/${id}/cancel`),
  reconfirm: (id) => request('POST', `/reservation/bookings/${id}/reconfirm`),
  history: (id) => request('GET', `/reservation/bookings/${id}/history`),

  // Paiement : portefeuille du passager (identifié par le header X-User-Id)
  wallet: (userId) => request('GET', '/paiement/wallets/me', null, { userId }),
  createWallet: (userId) =>
    request('POST', '/paiement/wallets', null, { body: { ownerId: String(userId), initialBalance: 0 } }),
  deposit: (userId, amount) =>
    request('POST', '/paiement/wallets/me/deposit', null,
      { userId, body: { amount, description: 'Rechargement depuis le front' } }),

  // Notification (Node.js)
  notifications: (userId) => request('GET', `/notification/api/notifications/user/${userId}`),
  markRead: (id) => request('PATCH', `/notification/api/notifications/${id}/read`),
};

// Tous les appels passent par le Gateway (8888) grâce au proxy Vite : /api/<service>/...
const BASE = '/api';

async function request(method, path, params) {
  const url = new URL(BASE + path, window.location.origin);
  if (params) {
    Object.entries(params).forEach(([k, v]) => {
      if (v !== undefined && v !== null && v !== '') url.searchParams.set(k, v);
    });
  }
  const res = await fetch(url.pathname + url.search, { method });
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

  // Notification (Node.js)
  notifications: (userId) => request('GET', `/notification/api/notifications/user/${userId}`),
  markRead: (id) => request('PATCH', `/notification/api/notifications/${id}/read`),
};

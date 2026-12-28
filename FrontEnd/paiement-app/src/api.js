// Vite relaie les appels /api vers le Gateway RoadMates.
async function request(path, { userId, body, signal } = {}) {
  const headers = { Accept: 'application/json' };
  if (userId != null) headers['X-User-Id'] = String(userId);
  if (body) headers['Content-Type'] = 'application/json';
  const response = await fetch('/api' + path, {
    method: body ? 'POST' : 'GET',
    headers,
    body: JSON.stringify(body),
    signal,
  });
  if (!response.ok) {
    if (response.status === 404 && path === '/paiement/wallets/me') return null;
    const data = await response.json().catch(() => null);
    throw new Error(data?.message || data?.detail || `Service indisponible (${response.status}).`);
  }
  return response.json();
}

export const api = {
  wallet: (userId, signal) => request('/paiement/wallets/me', { userId, signal }),
  transactions: (userId, signal) => request('/paiement/transactions', { userId, signal }),
  bookings: (userId, signal) => request(`/reservation/bookings/passenger/${userId}`, { signal }),
  createWallet: (userId) => request('/paiement/wallets', {
    body: { ownerId: String(userId), initialBalance: 0 },
  }),
  deposit: (userId, amount) => request('/paiement/wallets/me/deposit', {
    userId, body: { amount, description: 'Rechargement du portefeuille' },
  }),
};

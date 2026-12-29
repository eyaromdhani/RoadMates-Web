import keycloak from './keycloak.js';

// Tous les appels passent par la Gateway
const BASE = '/api';

async function request(method, path, params, { body, userId } = {}) {

    // Vérification de l'authentification
    if (!keycloak.authenticated) {
        throw new Error('Utilisateur non authentifié');
    }

    // Renouvellement du JWT
    try {
        await keycloak.updateToken(30);
    } catch {
        await keycloak.login();
        throw new Error('Session expirée');
    }

    const url = new URL(BASE + path, window.location.origin);

    if (params) {
        Object.entries(params).forEach(([k, v]) => {
            if (v !== undefined && v !== null && v !== '') {
                url.searchParams.set(k, v);
            }
        });
    }

    const headers = {};

    // Authentification Keycloak
    headers['Authorization'] = `Bearer ${keycloak.token}`;

    if (body !== undefined) {
        headers['Content-Type'] = 'application/json';
    }

    // Compatibilité temporaire avec les services existants
    if (userId !== undefined) {
        headers['X-User-Id'] = String(userId);
    }

    const res = await fetch(url.pathname + url.search, {
        method,
        headers,
        body: body !== undefined ? JSON.stringify(body) : undefined,
    });

    const text = await res.text();
    let data = null;

    try {
        data = text ? JSON.parse(text) : null;
    } catch {
        data = text;
    }

    if (!res.ok) {

        if (res.status === 401) {
            throw new Error('Authentification requise ou token invalide');
        }

        if (res.status === 403) {
            throw new Error('Accès refusé : permissions insuffisantes');
        }

        const msg =
            (data && (data.message || data.error)) ||
            `Erreur ${res.status}`;

        throw new Error(msg);
    }

    return data;
}

export const api = {

    // ==================== TRAJETS ====================

    rides: (from, to) =>
        request('GET', '/trajets/api/rides', { from, to }),

    // ==================== AVIS ====================

    trustScore: (userId) =>
        request('GET', `/avis/users/${userId}/trust-score`),

    // ==================== RESERVATION ====================

    myBookings: (passengerId) =>
        request('GET', `/reservation/bookings/passenger/${passengerId}`),

    book: (rideId, passengerId, seats) =>
        request('POST', '/reservation/bookings',
            { rideId, passengerId, seats }),

    joinWaitlist: (rideId, passengerId, seats) =>
        request('POST', '/reservation/bookings/waitlist',
            { rideId, passengerId, seats }),

    waitlistPosition: (id) =>
        request('GET', `/reservation/bookings/${id}/waitlist-position`),

    confirm: (id) =>
        request('POST', `/reservation/bookings/${id}/confirm`),

    cancel: (id) =>
        request('POST', `/reservation/bookings/${id}/cancel`),

    reconfirm: (id) =>
        request('POST', `/reservation/bookings/${id}/reconfirm`),

    history: (id) =>
        request('GET', `/reservation/bookings/${id}/history`),

    // ==================== PAIEMENT / WALLET ====================

    wallet: (userId) =>
        request('GET', '/paiement/wallets/me', null, { userId }),

    createWallet: (userId) =>
        request('POST', '/paiement/wallets', null, {
            body: {
                ownerId: String(userId),
                initialBalance: 0
            }
        }),

    deposit: (userId, amount) =>
        request('POST', '/paiement/wallets/me/deposit', null, {
            userId,
            body: {
                amount,
                description: 'Rechargement depuis le front'
            }
        }),

    // ==================== NOTIFICATION ====================

    notifications: (userId) =>
        request('GET', `/notification/api/notifications/user/${userId}`),

    markRead: (id) =>
        request('PATCH', `/notification/api/notifications/${id}/read`),
};
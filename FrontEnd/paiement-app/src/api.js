import { getPaymentAccessToken } from './paymentAuth.js';

// Tous les appels passent par la Gateway RoadMates
async function request(path, { userId, body, signal } = {}) {

    // Récupération du JWT depuis la session Keycloak active
    const token = await getPaymentAccessToken();

    const headers = {
        Accept: 'application/json',
        Authorization: `Bearer ${token}`
    };

    // Compatibilité temporaire avec le backend existant
    if (userId != null) {
        headers['X-User-Id'] = String(userId);
    }

    if (body !== undefined) {
        headers['Content-Type'] = 'application/json';
    }

    const response = await fetch('/api' + path, {

        method: body !== undefined ? 'POST' : 'GET',

        headers,

        body: body !== undefined
            ? JSON.stringify(body)
            : undefined,

        signal,

    });

    // ==================== GESTION DES ERREURS ====================

    if (!response.ok) {

        // Wallet non encore créé
        if (
            response.status === 404 &&
            path === '/paiement/wallets/me'
        ) {
            return null;
        }

        if (response.status === 401) {
            throw new Error(
                'Authentification requise ou token invalide.'
            );
        }

        if (response.status === 403) {
            throw new Error(
                'Accès refusé : permissions insuffisantes.'
            );
        }

        const data = await response.json().catch(() => null);

        throw new Error(
            data?.message ||
            data?.detail ||
            `Service indisponible (${response.status}).`
        );

    }

    return response.json();

}

// ==================== API PAIEMENT ====================

export const api = {

    // Consultation du Wallet
    wallet: (userId, signal) =>
        request('/paiement/wallets/me', {
            userId,
            signal
        }),

    // Historique des transactions
    transactions: (userId, signal) =>
        request('/paiement/transactions', {
            userId,
            signal
        }),

    // Réservations du passager
    bookings: (userId, signal) =>
        request(`/reservation/bookings/passenger/${userId}`, {
            signal
        }),

    // Création du Wallet
    createWallet: (userId) =>
        request('/paiement/wallets', {
            body: {
                ownerId: String(userId),
                initialBalance: 0
            },
        }),

    // Rechargement du Wallet
    deposit: (userId, amount) =>
        request('/paiement/wallets/me/deposit', {
            userId,
            body: {
                amount,
                description: 'Rechargement du portefeuille'
            },
        }),

};
import keycloak from './keycloak.js';

const BASE = '/api';

async function request(method, path, { body, userId } = {}) {
    const headers = {};

    // Vérification de l'authentification
    if (!keycloak.authenticated) {
        throw new Error('Utilisateur non authentifié');
    }

    // Renouvellement automatique du token
    try {
        await keycloak.updateToken(30);
    } catch {
        await keycloak.login();
        throw new Error('Session expirée');
    }

    // Envoi du JWT à la Gateway
    headers['Authorization'] = `Bearer ${keycloak.token}`;

    if (body !== undefined) {
        headers['Content-Type'] = 'application/json';
    }

    // Compatibilité temporaire avec le backend existant
    if (userId !== undefined) {
        headers['X-User-Id'] = String(userId);
    }

    let res;

    try {
        res = await fetch(BASE + path, {
            method,
            headers,
            body: body !== undefined ? JSON.stringify(body) : undefined,
        });
    } catch {
        throw new Error('Serveur injoignable');
    }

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
            (data && typeof data === 'object' &&
                (data.message || data.error)) ||
            `Erreur ${res.status}`;

        throw new Error(msg);
    }

    return data;
}

const RIDES = '/trajets/api/rides';

export const api = {

    // Trajets du conducteur

    myRides: (driverId) =>
        request('GET', `${RIDES}/driver/${driverId}`),

    publishRide: (driverId, ride) =>
        request('POST', RIDES, {
            userId: driverId,
            body: ride
        }),

    updateRide: (driverId, id, changes) =>
        request('PUT', `${RIDES}/${id}`, {
            userId: driverId,
            body: changes
        }),

    cancelRide: (driverId, id, reason) =>
        request('POST', `${RIDES}/${id}/cancel`, {
            userId: driverId,
            body: { reason }
        }),

    startRide: (driverId, id) =>
        request('POST', `${RIDES}/${id}/start`, {
            userId: driverId
        }),

    completeRide: (driverId, id) =>
        request('POST', `${RIDES}/${id}/complete`, {
            userId: driverId
        }),

    deleteRide: (id) =>
        request('DELETE', `${RIDES}/${id}`),

    // Véhicules

    vehicles: (ownerId) =>
        request('GET', `${RIDES}/vehicles/owner/${ownerId}`),

    createVehicle: (vehicle) =>
        request('POST', `${RIDES}/vehicles`, {
            body: vehicle
        }),

    updateVehicle: (id, vehicle) =>
        request('PUT', `${RIDES}/vehicles/${id}`, {
            body: vehicle
        }),

    deleteVehicle: (id) =>
        request('DELETE', `${RIDES}/vehicles/${id}`),

    // Communication avec le microservice Avis

    trustScore: (userId) =>
        request('GET', `/avis/users/${userId}/trust-score`),
};
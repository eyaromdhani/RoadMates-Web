import type { UserNotification } from '../types/avis';
import keycloak from '../keycloak';

const NOTIF_BASE = '/api/notification/api/notifications';

async function authHeaders() {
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

    return {
        Authorization: `Bearer ${keycloak.token}`,
    };
}

export const notificationService = {
    async getByUser(userId: string): Promise<UserNotification[]> {
        const res = await fetch(
            `${NOTIF_BASE}/user/${encodeURIComponent(userId)}`,
            {
                headers: await authHeaders(),
            }
        );

        if (!res.ok) {
            throw new Error(`Notifications indisponibles (${res.status})`);
        }

        return (await res.json()) as UserNotification[];
    },

    async markRead(id: string): Promise<void> {
        const res = await fetch(
            `${NOTIF_BASE}/${encodeURIComponent(id)}/read`,
            {
                method: 'PATCH',
                headers: await authHeaders(),
            }
        );

        if (!res.ok) {
            throw new Error(`Erreur notification (${res.status})`);
        }
    },
};
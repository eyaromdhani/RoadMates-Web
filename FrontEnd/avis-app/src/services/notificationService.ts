import type { UserNotification } from '../types/avis';

const NOTIF_BASE = '/api/notification/api/notifications';

export const notificationService = {
  async getByUser(userId: string): Promise<UserNotification[]> {
    const res = await fetch(`${NOTIF_BASE}/user/${encodeURIComponent(userId)}`);
    if (!res.ok) {
      throw new Error(`Notifications indisponibles (${res.status})`);
    }
    return (await res.json()) as UserNotification[];
  },

  async markRead(id: string): Promise<void> {
    const res = await fetch(`${NOTIF_BASE}/${encodeURIComponent(id)}/read`, {
      method: 'PATCH',
    });
    if (!res.ok) {
      throw new Error(`Impossible de marquer la notification comme lue (${res.status})`);
    }
  },
};

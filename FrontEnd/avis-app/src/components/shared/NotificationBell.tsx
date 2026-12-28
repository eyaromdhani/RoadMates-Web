import { useCallback, useEffect, useState } from 'react';
import { notificationService } from '../../services/notificationService';
import type { UserNotification } from '../../types/avis';
import { formatDateTime } from '../../utils/format';

export default function NotificationBell({ userId }: { userId: string }) {
  const [open, setOpen] = useState(false);
  const [items, setItems] = useState<UserNotification[]>([]);
  const [error, setError] = useState(false);

  const load = useCallback(async () => {
    if (!userId.trim()) {
      setItems([]);
      return;
    }
    try {
      const list = await notificationService.getByUser(userId.trim());
      list.sort((a, b) => new Date(b.createdAt).getTime() - new Date(a.createdAt).getTime());
      setItems(list);
      setError(false);
    } catch {
      setError(true);
    }
  }, [userId]);

  useEffect(() => {
    load();
    const timer = setInterval(load, 10000);
    return () => clearInterval(timer);
  }, [load]);

  const unreadCount = items.filter((n) => !n.read).length;

  const handleMarkRead = async (id: string) => {
    try {
      await notificationService.markRead(id);
      setItems((prev) => prev.map((n) => (n.id === id ? { ...n, read: true } : n)));
    } catch {
      // ignore
    }
  };

  return (
    <div style={{ position: 'relative' }}>
      <button
        type="button"
        className="ghost sm"
        aria-label="Notifications"
        aria-expanded={open}
        onClick={() => {
          setOpen((v) => !v);
          load();
        }}
        style={{ position: 'relative' }}
      >
        <i className="ti ti-bell" />
        {unreadCount > 0 && <span className="count">{unreadCount}</span>}
      </button>

      {open && (
        <div
          className="card stack"
          role="region"
          aria-label="Centre de notifications"
          style={{
            position: 'absolute',
            right: 0,
            top: 'calc(100% + 8px)',
            width: 340,
            maxHeight: 400,
            overflowY: 'auto',
            zIndex: 40,
            padding: 14,
            gap: 10,
          }}
        >
          <div className="row-between">
            <strong style={{ fontSize: 14 }}>Notifications ({unreadCount} non lues)</strong>
            <button type="button" className="ghost sm" onClick={() => setOpen(false)} aria-label="Fermer">
              <i className="ti ti-x" />
            </button>
          </div>

          {error ? (
            <p className="muted" style={{ margin: 0 }}>Service Notification indisponible.</p>
          ) : items.length === 0 ? (
            <p className="muted" style={{ margin: 0 }}>Aucune notification pour cet utilisateur.</p>
          ) : (
            items.slice(0, 15).map((n) => (
              <div
                key={n.id}
                style={{
                  padding: 10,
                  borderRadius: 10,
                  background: n.read ? 'var(--bg)' : 'var(--brand-soft)',
                  border: '1px solid var(--line)',
                  fontSize: 13,
                }}
              >
                <div className="row-between">
                  <strong>{n.title}</strong>
                  {!n.read && (
                    <button
                      type="button"
                      className="ghost sm"
                      style={{ padding: '2px 6px', fontSize: 11 }}
                      onClick={() => handleMarkRead(n.id)}
                    >
                      Lu
                    </button>
                  )}
                </div>
                {n.content && <p style={{ margin: '4px 0', color: 'var(--ink-2)' }}>{n.content}</p>}
                <span className="muted" style={{ fontSize: 11 }}>{formatDateTime(n.createdAt)}</span>
              </div>
            ))
          )}
        </div>
      )}
    </div>
  );
}

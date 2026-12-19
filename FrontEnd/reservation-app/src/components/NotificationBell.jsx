import { useCallback, useEffect, useRef, useState } from 'react';
import { api } from '../api.js';
import { timeAgo } from '../format.js';

export default function NotificationBell({ userId }) {
  const [items, setItems] = useState([]);
  const [open, setOpen] = useState(false);
  const [ring, setRing] = useState(false);
  const lastCount = useRef(0);
  const box = useRef(null);

  const load = useCallback(async () => {
    try {
      const list = await api.notifications(userId);
      list.sort((a, b) => new Date(b.createdAt) - new Date(a.createdAt));
      const unread = list.filter((n) => !n.read).length;
      if (unread > lastCount.current) { setRing(true); setTimeout(() => setRing(false), 1200); }
      lastCount.current = unread;
      setItems(list);
    } catch {
      setItems([]);
    }
  }, [userId]);

  useEffect(() => {
    lastCount.current = 0;
    load();
    const t = setInterval(load, 8000);
    return () => clearInterval(t);
  }, [load]);

  useEffect(() => {
    const close = (e) => { if (box.current && !box.current.contains(e.target)) setOpen(false); };
    document.addEventListener('mousedown', close);
    return () => document.removeEventListener('mousedown', close);
  }, []);

  async function read(n) {
    if (n.read) return;
    try {
      await api.markRead(n.id);
      setItems((l) => l.map((x) => (x.id === n.id ? { ...x, read: true } : x)));
      lastCount.current = Math.max(0, lastCount.current - 1);
    } catch { /* ignoré */ }
  }

  const unread = items.filter((n) => !n.read).length;

  return (
    <div className="bell" ref={box}>
      <button className={`bell-btn ${ring ? 'ring' : ''}`} onClick={() => setOpen((o) => !o)} aria-label="Notifications">
        <i className="ti ti-bell" />
        {unread > 0 && <span className="dot-count">{unread}</span>}
      </button>
      {open && (
        <div className="panel">
          <div className="panel-head">
            <b>Notifications</b>
            <span>{unread} non lue{unread > 1 ? 's' : ''}</span>
          </div>
          {items.length === 0 && <p className="panel-empty">Rien de nouveau pour l’instant.</p>}
          <ul>
            {items.slice(0, 12).map((n) => (
              <li key={n.id} className={n.read ? '' : 'unread'} onClick={() => read(n)}>
                <b>{n.title}</b>
                {n.content && <p>{n.content}</p>}
                <small>{timeAgo(n.createdAt)}</small>
              </li>
            ))}
          </ul>
        </div>
      )}
    </div>
  );
}

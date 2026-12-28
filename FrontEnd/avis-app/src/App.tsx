import { useCallback, useEffect, useState } from 'react';
import AdminScreen from './components/screens/AdminScreen';
import MyReviewsScreen from './components/screens/MyReviewsScreen';
import RankedSearchScreen from './components/screens/RankedSearchScreen';
import ReputationScreen from './components/screens/ReputationScreen';
import NotificationBell from './components/shared/NotificationBell';
import Toasts, { type ToastItem } from './components/shared/Toasts';
import { USER_PROFILES } from './utils/format';

type TabId = 'reviews' | 'reputation' | 'search' | 'admin';

const HERO: Record<TabId, [string, string]> = {
  reviews: ['Mes avis', 'Déposez vos avis en attente et gérez vos avis publiés.'],
  reputation: ['Réputation & Activité', 'Votre score de confiance, les avis reçus et le suivi de vos trajets publiés.'],
  search: ['Recherche classée par réputation', 'Trouvez des trajets triés selon la fiabilité du conducteur et consultez leur fiche fiabilité.'],
  admin: ['Administration & Démonstration', 'Outils techniques séparés de l’espace utilisateur (génération de droits, maintenance, inspection rideId, supervision).'],
};

const STORAGE_KEY = 'roadmates_avis_user_id';

export default function App() {
  const [tab, setTab] = useState<TabId>('reviews');
  const [userId, setUserId] = useState<string>(() => localStorage.getItem(STORAGE_KEY) || '1');
  const [customMode, setCustomMode] = useState(false);
  const [toasts, setToasts] = useState<ToastItem[]>([]);
  const [refreshTick, setRefreshTick] = useState(0);

  useEffect(() => {
    localStorage.setItem(STORAGE_KEY, userId);
  }, [userId]);

  const notify = useCallback((text: string, tone: 'green' | 'red' | 'amber' = 'green') => {
    const id = Math.random().toString(36).slice(2);
    setToasts((prev) => [...prev, { id, text, tone }]);
    setTimeout(() => setToasts((prev) => prev.filter((x) => x.id !== id)), 4500);
  }, []);

  const [title, subtitle] = HERO[tab];

  return (
    <div className="app">
      <header className="topbar">
        <div className="brand">
          <img
            src="/roadmates-logo.jpg"
            alt="RoadMates — Voyagez ensemble, en toute confiance"
            className="brand-logo-img"
          />
          <small>Avis</small>
        </div>

        <nav className="tabs" aria-label="Navigation principale">
          <button type="button" className={tab === 'reviews' ? 'on' : ''} onClick={() => setTab('reviews')}>
            <i className="ti ti-star" /> Mes avis
          </button>
          <button type="button" className={tab === 'reputation' ? 'on' : ''} onClick={() => setTab('reputation')}>
            <i className="ti ti-award" /> Réputation & Activité
          </button>
          <button type="button" className={tab === 'search' ? 'on' : ''} onClick={() => setTab('search')}>
            <i className="ti ti-search" /> Recherche fiable
          </button>
          <button
            type="button"
            className={`admin-tab ${tab === 'admin' ? 'on' : ''}`}
            onClick={() => setTab('admin')}
          >
            <i className="ti ti-settings" /> Admin / Démo
          </button>
        </nav>

        <div className="right">
          <div className="who">
            <i className="ti ti-user" />
            {!customMode && USER_PROFILES.some((p) => p.id === userId) ? (
              <select
                aria-label="Profil utilisateur courant"
                value={userId}
                onChange={(e) => {
                  if (e.target.value === '__custom__') {
                    setCustomMode(true);
                  } else {
                    setUserId(e.target.value);
                  }
                }}
                style={{ border: 0, background: 'transparent', outline: 'none' }}
              >
                {USER_PROFILES.map((p) => (
                  <option key={p.id} value={p.id}>
                    {p.fullName}
                  </option>
                ))}
                <option value="__custom__">Autre ID…</option>
              </select>
            ) : (
              <>
                <input
                  value={userId}
                  onChange={(e) => setUserId(e.target.value)}
                  placeholder="ID utilisateur…"
                  aria-label="Identifiant utilisateur courant"
                />
                <button
                  type="button"
                  className="ghost sm"
                  style={{ padding: '2px 6px' }}
                  onClick={() => {
                    setCustomMode(false);
                    setUserId(USER_PROFILES[0].id);
                  }}
                  title="Revenir aux profils"
                >
                  <i className="ti ti-list" />
                </button>
              </>
            )}
          </div>
          <NotificationBell userId={userId} />
        </div>
      </header>

      <section className={`hero ${tab === 'admin' ? 'admin-hero' : ''}`}>
        <div className="hero-inner">
          <h1>{title}</h1>
          <p>{subtitle}</p>
        </div>
      </section>

      <main className="content">
        {tab === 'reviews' && (
          <MyReviewsScreen
            userId={userId}
            notify={notify}
            onReviewsChanged={() => setRefreshTick((t) => t + 1)}
          />
        )}
        {tab === 'reputation' && <ReputationScreen key={refreshTick} userId={userId} notify={notify} />}
        {tab === 'search' && <RankedSearchScreen />}
        {tab === 'admin' && <AdminScreen notify={notify} />}
      </main>

      <Toasts toasts={toasts} />
    </div>
  );
}

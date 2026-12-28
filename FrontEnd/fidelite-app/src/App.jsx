import { useCallback, useEffect, useState } from 'react';
import { api } from './api.js';
import { DRIVERS, PASSENGERS } from './people.js';
import Account from './components/Account.jsx';
import Rewards from './components/Rewards.jsx';
import Participations from './components/Participations.jsx';
import Admin from './components/Admin.jsx';
import Wallet from './components/Wallet.jsx';
import PaymentTab from './components/PaymentTab.jsx';
import Toasts from './components/Toasts.jsx';

const HERO = {
  account: ['Votre fidélité', 'Gagnez des points à chaque trajet et à chaque avis, débloquez des badges et montez de niveau.'],
  rewards: ['Récompenses', 'Échangez vos points contre du crédit dans votre portefeuille RoadMates.'],
  rides: ['Mes trajets', 'Les points sont crédités automatiquement à la fin du trajet. Vous pouvez aussi forcer le règlement ici.'],
  admin: ['Administration', 'Gérez le catalogue des récompenses et des badges.'],
  payment: ['Vos paiements', 'Consultez votre portefeuille, vos opérations et les services liés à vos trajets.'],
};

export default function App() {
  const [tab, setTab] = useState('account');
  const [userId, setUserId] = useState(PASSENGERS[0].id);
  const [paymentBookingId, setPaymentBookingId] = useState('');

  const [account, setAccount] = useState(undefined);   // undefined = chargement, null = pas encore de compte
  const [accountError, setAccountError] = useState(null);
  const [history, setHistory] = useState([]);
  const [earned, setEarned] = useState([]);
  const [trust, setTrust] = useState(null);
  const [rewards, setRewards] = useState([]);
  const [badges, setBadges] = useState([]);
  const [catalogError, setCatalogError] = useState(null);
  const [toasts, setToasts] = useState([]);

  const notify = useCallback((text, tone = 'green') => {
    const id = Math.random().toString(36).slice(2);
    setToasts((t) => [...t, { id, text, tone }]);
    setTimeout(() => setToasts((t) => t.filter((x) => x.id !== id)), 4500);
  }, []);

  const loadAccount = useCallback(async () => {
    try {
      const a = await api.account(userId);
      const [h, b] = await Promise.all([api.history(userId), api.earnedBadges(userId)]);
      setAccount(a);
      setHistory(h);
      setEarned(b);
      setAccountError(null);
    } catch (e) {
      if (e.status === 404) {
        // Pas encore de compte : c'est normal tant que l'utilisateur n'a rien gagné
        setAccount(null); setHistory([]); setEarned([]); setAccountError(null);
      } else {
        setAccountError(e.message);
      }
    }
  }, [userId]);

  const loadCatalog = useCallback(async () => {
    try {
      const [r, b] = await Promise.all([api.rewards(), api.badges()]);
      setRewards(r);
      setBadges(b);
      setCatalogError(null);
    } catch (e) {
      setCatalogError(e.message);
    }
  }, []);

  // Quand on change d'utilisateur : on repart de zéro
  useEffect(() => {
    setAccount(undefined); setHistory([]); setEarned([]); setTrust(null);
    api.trustScore(userId).then(setTrust).catch(() => setTrust(null));
  }, [userId]);

  // Rafraîchissement automatique : les événements asynchrones (BookingConfirmed, avis) font bouger les points
  useEffect(() => {
    loadAccount();
    const t = setInterval(loadAccount, 8000);
    return () => clearInterval(t);
  }, [loadAccount]);

  useEffect(() => { loadCatalog(); }, [loadCatalog]);

  // Le solde du portefeuille change quand des points sont échangés
  const walletKey = history.filter((h) => h.type === 'REDEMPTION').length;
  const [title, subtitle] = HERO[tab];

  return (
      <div className="app">
        <header className="topbar">
          <div className="brand">
            <span className="logo"><i className="ti ti-car" /></span>
            <span>Road<b>Mates</b></span>
            <small>{tab === 'payment' ? 'Paiement' : 'Fidélité'}</small>
          </div>
          <nav className="tabs">
            <button className={tab === 'account' ? 'on' : ''} onClick={() => setTab('account')}>
              <i className="ti ti-award" /> Mon compte
            </button>
            <button className={tab === 'rewards' ? 'on' : ''} onClick={() => setTab('rewards')}>
              <i className="ti ti-gift" /> Récompenses
            </button>
            <button className={tab === 'rides' ? 'on' : ''} onClick={() => setTab('rides')}>
              <i className="ti ti-route" /> Mes trajets
            </button>
            <button className={tab === 'admin' ? 'on' : ''} onClick={() => setTab('admin')}>
              <i className="ti ti-settings" /> Administration
            </button>
            <button className={tab === 'payment' ? 'on' : ''} onClick={() => setTab('payment')}>
              <i className="ti ti-wallet" /> Paiement
            </button>
          </nav>
          <div className="right">
            <label className="who">
              <i className="ti ti-user" />
              <select value={userId} onChange={(e) => setUserId(e.target.value)}>
                <optgroup label="Passagers">
                  {PASSENGERS.map((p) => <option key={p.id} value={p.id}>{p.name}</option>)}
                </optgroup>
                <optgroup label="Conducteurs">
                  {DRIVERS.map((d) => <option key={d.id} value={d.id}>{d.name}</option>)}
                </optgroup>
              </select>
            </label>
            <Wallet userId={userId} refreshKey={walletKey} notify={notify} />
          </div>
        </header>

        <section className="hero">
          <h1>{title}</h1>
          <p>{subtitle}</p>
        </section>

        <main className="content">
          {tab === 'account' && (
              <Account
                  userId={userId}
                  account={account}
                  error={accountError}
                  history={history}
                  earned={earned}
                  allBadges={badges}
                  trust={trust}
                  notify={notify}
                  reload={loadAccount}
                  goRewards={() => setTab('rewards')}
              />
          )}
          {tab === 'rewards' && (
              <Rewards
                  userId={userId}
                  account={account}
                  history={history}
                  rewards={rewards}
                  error={catalogError}
                  notify={notify}
                  reload={loadAccount}
              />
          )}
          {tab === 'rides' && (
              <Participations
                  userId={userId}
                  history={history}
                  notify={notify}
                  reload={loadAccount}
                  onOpenPayment={() => setTab('payment')}
                  onPayBooking={(id) => { setPaymentBookingId(String(id)); setTab('payment'); }}
              />
          )}
          {tab === 'admin' && (
              <Admin rewards={rewards} badges={badges} error={catalogError} notify={notify} reload={loadCatalog} />
          )}
          {tab === 'payment' && <PaymentTab userId={userId} notify={notify} preselectedBookingId={paymentBookingId} />}
        </main>

        <Toasts toasts={toasts} />
      </div>
  );
}

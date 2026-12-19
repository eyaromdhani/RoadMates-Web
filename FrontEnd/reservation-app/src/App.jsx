import { useCallback, useEffect, useState } from 'react';
import { api } from './api.js';
import RideSearch from './components/RideSearch.jsx';
import MyBookings from './components/MyBookings.jsx';
import NotificationBell from './components/NotificationBell.jsx';
import Toasts from './components/Toasts.jsx';
import Wallet from './components/Wallet.jsx';

const PASSENGERS = [1, 2, 3, 4, 5];

export default function App() {
  const [tab, setTab] = useState('rides');
  const [passengerId, setPassengerId] = useState(1);
  const [bookings, setBookings] = useState([]);
  const [bookingsError, setBookingsError] = useState(null);
  const [toasts, setToasts] = useState([]);

  const notify = useCallback((text, tone = 'green') => {
    const id = Math.random().toString(36).slice(2);
    setToasts((t) => [...t, { id, text, tone }]);
    setTimeout(() => setToasts((t) => t.filter((x) => x.id !== id)), 4500);
  }, []);

  const loadBookings = useCallback(async () => {
    try {
      const list = await api.myBookings(passengerId);
      list.sort((a, b) => new Date(b.requestedAt) - new Date(a.requestedAt));
      setBookings(list);
      setBookingsError(null);
    } catch (e) {
      setBookingsError(e.message);
    }
  }, [passengerId]);

  // Rafraîchissement automatique : les événements asynchrones (A1, A2, A3) changent les statuts
  useEffect(() => {
    loadBookings();
    const t = setInterval(loadBookings, 8000);
    return () => clearInterval(t);
  }, [loadBookings]);

  // Le solde change quand une réservation est payée ou remboursée
  const walletKey = bookings.map((b) => `${b.id}:${b.status}:${b.amountPaid ?? 0}:${b.amountRefunded ?? 0}`).join('|');

  const active = bookings.filter((b) => ['EN_ATTENTE', 'CONFIRMEE', 'LISTE_ATTENTE'].includes(b.status)).length;

  return (
    <div className="app">
      <header className="topbar">
        <div className="brand">
          <span className="logo"><i className="ti ti-car" /></span>
          <span>Road<b>Mates</b></span>
        </div>
        <nav className="tabs">
          <button className={tab === 'rides' ? 'on' : ''} onClick={() => setTab('rides')}>
            <i className="ti ti-route" /> Trajets
          </button>
          <button className={tab === 'bookings' ? 'on' : ''} onClick={() => setTab('bookings')}>
            <i className="ti ti-ticket" /> Mes réservations
            {active > 0 && <span className="count">{active}</span>}
          </button>
        </nav>
        <div className="right">
          <label className="who">
            <i className="ti ti-user" />
            <select value={passengerId} onChange={(e) => setPassengerId(Number(e.target.value))}>
              {PASSENGERS.map((p) => <option key={p} value={p}>Passager {p}</option>)}
            </select>
          </label>
          <Wallet userId={passengerId} refreshKey={walletKey} notify={notify} />
          <NotificationBell userId={passengerId} />
        </div>
      </header>

      <section className="hero">
        <h1>{tab === 'rides' ? 'Où allez-vous aujourd’hui ?' : 'Vos réservations'}</h1>
        <p>
          {tab === 'rides'
            ? 'Trouvez un trajet, réservez votre place en un clic et confirmez avant la fin du blocage.'
            : 'Suivez chaque réservation en temps réel : paiement, liste d’attente, annulation et fin du trajet.'}
        </p>
      </section>

      <main className="content">
        {tab === 'rides' ? (
          <RideSearch
            passengerId={passengerId}
            notify={notify}
            onBooked={() => { loadBookings(); setTab('bookings'); }}
          />
        ) : (
          <MyBookings
            bookings={bookings}
            error={bookingsError}
            notify={notify}
            reload={loadBookings}
            goSearch={() => setTab('rides')}
          />
        )}
      </main>

      <Toasts toasts={toasts} />
    </div>
  );
}

import { useCallback, useEffect, useState } from 'react';
import { api } from './api.js';
import RideSearch from './components/RideSearch.jsx';
import MyBookings from './components/MyBookings.jsx';
import NotificationBell from './components/NotificationBell.jsx';
import Toasts from './components/Toasts.jsx';
import Wallet from './components/Wallet.jsx';
import PaymentTab from '../../paiement-app/src/components/PaymentTab.jsx';

const PASSENGERS = [1, 2, 3, 4, 5];
const HERO = {
  rides: ['Où allez-vous aujourd’hui ?', 'Trouvez un trajet, réservez votre place en un clic et confirmez avant la fin du blocage.'],
  bookings: ['Vos réservations', 'Suivez chaque réservation en temps réel : paiement, liste d’attente, annulation et fin du trajet.'],
  payment: ['Mon portefeuille', 'Rechargez votre solde et suivez les paiements et remboursements de vos trajets.'],
};

export default function App() {
  const [tab, setTab] = useState('rides');
  const [passengerId, setPassengerId] = useState(1);
  const [paymentRevision, setPaymentRevision] = useState(0);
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
  const [title, subtitle] = HERO[tab];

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
          <button className={tab === 'payment' ? 'on' : ''} aria-current={tab === 'payment' ? 'page' : undefined}
            onClick={() => { setTab('payment'); window.scrollTo(0, 0); }}>
            <i className="ti ti-wallet" aria-hidden="true" /> Paiement
          </button>
        </nav>
        <div className="right">
          <label className="who">
            <i className="ti ti-user" />
            <select value={passengerId} onChange={(e) => setPassengerId(Number(e.target.value))}>
              {PASSENGERS.map((p) => <option key={p} value={p}>Passager {p}</option>)}
            </select>
          </label>
          {tab !== 'payment' && <Wallet userId={passengerId} refreshKey={walletKey} notify={notify} />}
          <NotificationBell userId={passengerId} />
        </div>
      </header>

      <section className="hero">
        <h1>{title}</h1>
        <p>{subtitle}</p>
      </section>

      <main className="content">
        {tab === 'rides' && (
          <RideSearch
            passengerId={passengerId}
            notify={notify}
            onBooked={() => { loadBookings(); setTab('bookings'); }}
          />
        )}
        {tab === 'bookings' && (
          <MyBookings
            bookings={bookings}
            error={bookingsError}
            notify={notify}
            reload={loadBookings}
            goSearch={() => setTab('rides')}
          />
        )}
        {tab === 'payment' && (
          <PaymentTab
            key={passengerId}
            userId={passengerId}
            bookings={bookings}
            refreshKey={`${walletKey}:${paymentRevision}`}
            refresh={() => setPaymentRevision((n) => n + 1)}
          />
        )}
      </main>

      <Toasts toasts={toasts} />
    </div>
  );
}

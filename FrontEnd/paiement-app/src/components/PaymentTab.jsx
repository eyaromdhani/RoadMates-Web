import { useEffect, useState } from 'react';
import { api } from '../api.js';
import { money } from '../format.js';
import Wallet from './Wallet.jsx';
import './PaymentTab.css';

const TYPES = {
  CREDIT: ['Rechargement', 'ti-plus'],
  TOPUP: ['Rechargement', 'ti-plus'],
  PAYMENT: ['Paiement', 'ti-ticket'],
  REFUND: ['Remboursement', 'ti-arrow-back-up'],
  PAYOUT: ['Versement conducteur', 'ti-car'],
  REWARD_CREDIT: ['Récompense fidélité', 'ti-gift'],
  PLATFORM_FEE: ['Frais de plateforme', 'ti-receipt'],
};

const FILTERS = {
  Toutes: null,
  Paiements: ['PAYMENT'],
  Remboursements: ['REFUND'],
  Recharges: ['CREDIT', 'TOPUP'],
};

const date = new Intl.DateTimeFormat('fr-FR', { dateStyle: 'medium', timeStyle: 'short' });

// Les trois lectures restent indépendantes si l'un des services est indisponible.
function useResource(fetchData, userId, refreshKey) {
  const [result, setResult] = useState({});

  useEffect(() => {
    if (!fetchData) return;
    const controller = new AbortController();
    const { signal } = controller;
    let timer;
    async function load() {
      try {
        const data = await fetchData(userId, signal);
        if (!signal.aborted) setResult({ data });
      } catch {
        if (!signal.aborted) setResult({ error: true });
      }
      if (!signal.aborted) timer = setTimeout(load, 8000);
    }
    load();
    return () => { controller.abort(); clearTimeout(timer); };
  }, [fetchData, userId, refreshKey]);

  return { ...result, setData: (data) => setResult({ data }) };
}

export default function PaymentTab({ userId, refreshKey, refresh, bookings }) {
  const [filter, setFilter] = useState('Toutes');
  const wallet = useResource(api.wallet, userId, refreshKey);
  const { data: items, error } = useResource(api.transactions, userId, refreshKey);
  // Dans l'onglet Réservation, la liste est déjà actualisée par l'application hôte.
  const { data: ownBookings = [] } = useResource(bookings ? null : api.bookings, userId, refreshKey);

  // Un remboursement peut référencer le paiement ou la réservation directement.
  const byReference = new Map();
  for (const b of bookings ?? ownBookings) {
    if (b.passengerId !== userId) continue;
    byReference.set(`booking:${b.id}`, b);
    if (b.paymentId) byReference.set(`payment:${b.paymentId}`, b);
  }
  const types = FILTERS[filter];
  const shown = types ? items?.filter((tx) => types.includes(tx.type)) : items;

  return (
    <div className="payment-tab">
      <Wallet userId={userId} wallet={wallet.data} unavailable={wallet.error} refresh={refresh}
        onChange={(data) => { wallet.setData(data); refresh(); }} />

      <section className="payment-history" aria-labelledby="history-title">
        <div className="history-head">
          <h2 id="history-title">Historique des opérations</h2>
          <div className="filters">
            {Object.keys(FILTERS).map((label) => (
              <button key={label} className={filter === label ? 'on' : ''} aria-pressed={filter === label}
                onClick={() => setFilter(label)}>{label}</button>
            ))}
          </div>
        </div>
        {error ? (
          <div className="alert" role="alert">
            Historique indisponible.
            <button className="link" onClick={refresh}>Réessayer</button>
          </div>
        ) : !shown ? (
          <p className="empty" role="status">Chargement des opérations…</p>
        ) : shown.length === 0 ? (
          <p className="empty">{items.length ? 'Aucune opération pour ce filtre.' : 'Aucune opération pour le moment.'}</p>
        ) : (
          <ul>
            {shown.map((tx) => (
              <Transaction key={tx.id} tx={tx}
                booking={byReference.get(tx.paymentId ? `payment:${tx.paymentId}` : tx.referenceId)} />
            ))}
          </ul>
        )}
      </section>
    </div>
  );
}

function Transaction({ tx, booking }) {
  const [label, icon] = TYPES[tx.type] ?? ['Opération', 'ti-wallet'];
  const debit = tx.type === 'PAYMENT' || tx.type === 'PLATFORM_FEE';
  const ride = booking?.ride;
  return (
    <li className={debit ? 'debit' : 'credit'}>
      <i className={`ti ${icon}`} aria-hidden="true" />
      <div>
        <strong>{label}</strong>
        {booking && (
          <small>
            {ride?.departure && ride?.arrival && <>{ride.departure} → {ride.arrival} · </>}
            Réservation #{booking.id}
          </small>
        )}
      </div>
      <time dateTime={tx.createdAt}>{date.format(new Date(tx.createdAt))}</time>
      <b>{debit ? '−' : '+'}{money(Math.abs(tx.amount))}</b>
    </li>
  );
}

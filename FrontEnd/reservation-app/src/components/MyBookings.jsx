import { useEffect, useState } from 'react';
import { api } from '../api.js';
import { STATUS, dt, money } from '../format.js';

const FILTERS = [
  { key: 'all', label: 'Toutes' },
  { key: 'active', label: 'En cours', match: ['EN_ATTENTE', 'CONFIRMEE', 'LISTE_ATTENTE'] },
  { key: 'done', label: 'Terminées', match: ['TERMINEE'] },
  { key: 'closed', label: 'Annulées / expirées', match: ['ANNULEE', 'EXPIREE'] },
];

export default function MyBookings({ bookings, error, notify, reload, goSearch }) {
  const [filter, setFilter] = useState('all');
  const f = FILTERS.find((x) => x.key === filter);
  const shown = f.match ? bookings.filter((b) => f.match.includes(b.status)) : bookings;

  const spent = bookings.reduce((s, b) => s + (b.amountPaid ?? 0) - (b.amountRefunded ?? 0), 0);
  const done = bookings.filter((b) => b.status === 'TERMINEE').length;
  const pending = bookings.filter((b) => b.status === 'EN_ATTENTE').length;

  return (
    <>
      <div className="stats">
        <Stat icon="ti-ticket" label="Réservations" value={bookings.length} />
        <Stat icon="ti-hourglass" label="À confirmer" value={pending} tone={pending ? 'amber' : undefined} />
        <Stat icon="ti-flag-check" label="Trajets effectués" value={done} />
        <Stat icon="ti-wallet" label="Dépensé" value={money(spent)} />
      </div>

      <div className="filters">
        {FILTERS.map((x) => (
          <button key={x.key} className={filter === x.key ? 'on' : ''} onClick={() => setFilter(x.key)}>{x.label}</button>
        ))}
        <button className="refresh" onClick={reload} aria-label="Rafraîchir"><i className="ti ti-refresh" /></button>
      </div>

      {error && <div className="alert"><i className="ti ti-plug-connected-x" /> {error} — Reservation est-il démarré ?</div>}

      {!error && shown.length === 0 && (
        <div className="empty">
          <i className="ti ti-ticket-off" />
          <h3>Aucune réservation ici</h3>
          <p>Réservez votre première place en quelques secondes.</p>
          <button className="primary" onClick={goSearch}><i className="ti ti-search" /> Voir les trajets</button>
        </div>
      )}

      <div className="list">
        {shown.map((b, i) => <BookingCard key={b.id} b={b} index={i} notify={notify} reload={reload} />)}
      </div>
    </>
  );
}

function Stat({ icon, label, value, tone }) {
  return (
    <div className={`stat ${tone ?? ''}`}>
      <i className={`ti ${icon}`} />
      <div><small>{label}</small><b>{value}</b></div>
    </div>
  );
}

function BookingCard({ b, index, notify, reload }) {
  const st = STATUS[b.status] ?? { label: b.status, tone: 'gray', icon: 'ti-help' };
  const ride = b.ride ?? {};
  const [busy, setBusy] = useState(null);
  const [askCancel, setAskCancel] = useState(false);
  const [refund, setRefund] = useState(null);
  const [history, setHistory] = useState(null);
  const [position, setPosition] = useState(null);

  useEffect(() => {
    if (b.status !== 'LISTE_ATTENTE') return;
    api.waitlistPosition(b.id).then(setPosition).catch(() => setPosition(null));
  }, [b.id, b.status]);

  async function run(kind, fn, success) {
    setBusy(kind);
    try {
      const r = await fn();
      notify(success(r), 'green');
      await reload();
      return r;
    } catch (e) {
      notify(e.message, 'red');
    } finally {
      setBusy(null);
    }
  }

  async function doCancel() {
    const r = await run('cancel', () => api.cancel(b.id),
      (res) => `Réservation annulée · remboursé ${money(res.amountRefunded)}`);
    setAskCancel(false);
    if (r) setRefund(r);
  }

  async function toggleHistory() {
    if (history) { setHistory(null); return; }
    try { setHistory(await api.history(b.id)); } catch (e) { notify(e.message, 'red'); }
  }

  const cancellable = ['EN_ATTENTE', 'CONFIRMEE', 'LISTE_ATTENTE'].includes(b.status);

  return (
    <article className={`booking tone-${st.tone}`} style={{ animationDelay: `${index * 50}ms` }}>
      <div className="booking-head">
        <div>
          <div className="booking-route">
            {ride.departure ?? '?'} <i className="ti ti-arrow-right" /> {ride.arrival ?? '?'}
          </div>
          <div className="booking-sub">
            <span><i className="ti ti-calendar-event" /> {dt(ride.departAt)}</span>
            <span><i className="ti ti-armchair" /> {b.seats} place{b.seats > 1 ? 's' : ''}</span>
            <span>#{b.id}</span>
          </div>
        </div>
        <span className={`badge ${st.tone}`}><i className={`ti ${st.icon}`} /> {st.label}</span>
      </div>

      {b.status === 'EN_ATTENTE' && b.expiresAt && <Countdown start={b.requestedAt} end={b.expiresAt} />}

      {b.status === 'LISTE_ATTENTE' && position && (
        <div className="info violet">
          <i className="ti ti-users" /> Position <b>{position.position}</b> sur {position.size}
          {position.seatsAhead > 0 && <> · {position.seatsAhead} place(s) demandée(s) avant vous</>}
        </div>
      )}

      {b.reconfirmationRequired && b.status === 'CONFIRMEE' && (
        <div className="info amber">
          <i className="ti ti-clock-exclamation" /> Le conducteur a changé l’horaire : reconfirmez avant {dt(b.reconfirmDeadline)}
        </div>
      )}

      {b.status === 'TERMINEE' && (
        <div className="info blue"><i className="ti ti-star" /> Trajet effectué : vous pouvez noter votre conducteur.</div>
      )}

      {(b.amountPaid || b.amountRefunded) ? (
        <div className="money">
          {b.amountPaid ? <span>Payé <b>{money(b.amountPaid)}</b></span> : null}
          {b.amountRefunded ? <span className="refund">Remboursé <b>{money(b.amountRefunded)}</b></span> : null}
          {b.lateCancellation && <span className="late">Annulation tardive</span>}
        </div>
      ) : null}

      {refund && (
        <div className="info green">
          <i className="ti ti-receipt-refund" /> {refund.message || `Politique ${refund.policy} : ${refund.refundPercent}% remboursé`}
        </div>
      )}

      {askCancel ? (
        <div className="confirm-box">
          <p>
            <i className="ti ti-alert-triangle" /> Annuler cette réservation ?
            {b.status === 'CONFIRMEE' && ' Le remboursement dépend du délai avant le départ (plus vous annulez tôt, plus il est élevé).'}
          </p>
          <div className="row">
            <button className="ghost" onClick={() => setAskCancel(false)}>Garder</button>
            <button className="danger" onClick={doCancel} disabled={busy === 'cancel'}>
              {busy === 'cancel' && <i className="ti ti-loader-2 spin" />} Oui, annuler
            </button>
          </div>
        </div>
      ) : (
        <div className="booking-actions">
          {b.status === 'EN_ATTENTE' && (
            <button className="primary" disabled={!!busy}
              onClick={() => run('pay', () => api.confirm(b.id), (r) => `Paiement accepté : ${money(r.amountPaid)}`)}>
              {busy === 'pay' ? <i className="ti ti-loader-2 spin" /> : <i className="ti ti-credit-card" />}
              Confirmer et payer · {money((ride.price ?? 0) * b.seats)}
            </button>
          )}
          {b.reconfirmationRequired && b.status === 'CONFIRMEE' && (
            <button className="primary" disabled={!!busy}
              onClick={() => run('reconfirm', () => api.reconfirm(b.id), () => 'Nouvel horaire accepté')}>
              <i className="ti ti-check" /> Accepter le nouvel horaire
            </button>
          )}
          {cancellable && (
            <button className="ghost" onClick={() => setAskCancel(true)} disabled={!!busy}>
              <i className="ti ti-x" /> Annuler
            </button>
          )}
          <button className="link" onClick={toggleHistory}>
            <i className={`ti ${history ? 'ti-chevron-up' : 'ti-history'}`} /> Historique
          </button>
        </div>
      )}

      {history && (
        <ol className="timeline">
          {history.length === 0 && <li>Aucun changement de statut.</li>}
          {history.map((h) => (
            <li key={h.id}>
              <span className="when">{dt(h.changedAt)}</span>
              {STATUS[h.oldStatus]?.label ?? h.oldStatus ?? 'Création'} <i className="ti ti-arrow-right" /> <b>{STATUS[h.newStatus]?.label ?? h.newStatus}</b>
            </li>
          ))}
        </ol>
      )}
    </article>
  );
}

// Compte à rebours du blocage de place (A1 fait expirer la réservation à la fin)
function Countdown({ start, end }) {
  const [now, setNow] = useState(Date.now());
  useEffect(() => {
    const t = setInterval(() => setNow(Date.now()), 1000);
    return () => clearInterval(t);
  }, []);
  const s = new Date(start).getTime();
  const e = new Date(end).getTime();
  const left = Math.max(0, e - now);
  const pct = Math.max(0, Math.min(100, (left / Math.max(1, e - s)) * 100));
  const mm = String(Math.floor(left / 60000)).padStart(2, '0');
  const ss = String(Math.floor((left % 60000) / 1000)).padStart(2, '0');
  const urgent = left < 2 * 60000;
  return (
    <div className={`countdown ${urgent ? 'urgent' : ''}`}>
      <div className="countdown-label">
        <span><i className="ti ti-lock" /> Place bloquée pour vous</span>
        <b>{left > 0 ? `${mm}:${ss}` : 'Expiration en cours…'}</b>
      </div>
      <div className="bar"><div style={{ width: `${pct}%` }} /></div>
    </div>
  );
}

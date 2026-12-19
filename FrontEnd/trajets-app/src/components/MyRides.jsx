import { useState } from 'react';
import { api } from '../api.js';
import { ACTIVE, RIDE_STATUS, cancelPreview, dt, money, toApiDate, toLocalInput } from '../format.js';

const FILTERS = [
  { key: 'all', label: 'Tous' },
  { key: 'active', label: 'En cours', match: ACTIVE },
  { key: 'done', label: 'Terminés', match: ['COMPLETED'] },
  { key: 'closed', label: 'Annulés', match: ['CANCELLED'] },
];

export default function MyRides({ driverId, rides, error, trust, notify, reload, goPublish }) {
  const [filter, setFilter] = useState('all');
  const f = FILTERS.find((x) => x.key === filter);
  const shown = f.match ? rides.filter((r) => f.match.includes(r.status)) : rides;

  const open = rides.filter((r) => r.status === 'OPEN' || r.status === 'FULL').length;
  const done = rides.filter((r) => r.status === 'COMPLETED').length;
  const hasRating = trust && trust.reviewCount > 0;

  return (
    <>
      <div className="stats">
        <Stat icon="ti-route" label="Trajets publiés" value={rides.length} />
        <Stat icon="ti-door-enter" label="Ouverts" value={open} />
        <Stat icon="ti-flag-check" label="Terminés" value={done} />
        <Stat icon="ti-star" label="Ma note" value={hasRating ? `${Number(trust.averageRating).toFixed(1)} / 5` : '—'} />
      </div>

      <div className="filters">
        {FILTERS.map((x) => (
          <button key={x.key} className={filter === x.key ? 'on' : ''} onClick={() => setFilter(x.key)}>{x.label}</button>
        ))}
        <button className="refresh" onClick={reload} aria-label="Rafraîchir"><i className="ti ti-refresh" /></button>
      </div>

      {error && <div className="alert"><i className="ti ti-plug-connected-x" /> {error} — le Gateway et Trajets sont-ils démarrés ?</div>}

      {!error && shown.length === 0 && (
        <div className="empty">
          <i className="ti ti-road-off" />
          <h3>Aucun trajet ici</h3>
          <p>Publiez votre premier trajet en quelques secondes.</p>
          <button className="primary" onClick={goPublish}><i className="ti ti-circle-plus" /> Publier un trajet</button>
        </div>
      )}

      <div className="grid">
        {shown.map((r, i) => (
          <RideCard key={r.id} ride={r} index={i} driverId={driverId} notify={notify} reload={reload} />
        ))}
      </div>
    </>
  );
}

function Stat({ icon, label, value }) {
  return (
    <div className="stat">
      <i className={`ti ${icon}`} />
      <div><small>{label}</small><b>{value}</b></div>
    </div>
  );
}

function RideCard({ ride, index, driverId, notify, reload }) {
  const st = RIDE_STATUS[ride.status] ?? { label: ride.status, tone: 'gray', icon: 'ti-help' };
  const [mode, setMode] = useState(null);      // 'edit' | 'cancel' | 'delete'
  const [busy, setBusy] = useState(null);
  const [report, setReport] = useState(null);  // bilan d'annulation ou de fin de trajet
  const [reason, setReason] = useState('');

  const total = ride.seatsTotal ?? 0;
  const left = ride.seatsAvailable ?? total;
  const v = ride.vehicle;
  const bookable = ride.status === 'OPEN' || ride.status === 'FULL';
  const finished = ride.status === 'COMPLETED' || ride.status === 'CANCELLED';

  async function run(kind, fn, onOk) {
    setBusy(kind);
    try {
      const r = await fn();
      onOk(r);
      await reload();
    } catch (e) {
      notify(e.message, 'red');
    } finally {
      setBusy(null);
    }
  }

  const start = () => run('start', () => api.startRide(driverId, ride.id),
    () => notify(`Trajet démarré. Bonne route !`, 'green'));

  const complete = () => run('complete', () => api.completeRide(driverId, ride.id), (r) => {
    setReport({ type: 'complete', ...r });
    notify(`Trajet terminé · revenu ${money(r.revenue)}`, 'green');
  });

  const cancel = () => run('cancel', () => api.cancelRide(driverId, ride.id, reason.trim()), (r) => {
    setReport({ type: 'cancel', ...r });
    setMode(null);
    notify('Trajet annulé', r.penaltyPoints > 0 ? 'amber' : 'green');
  });

  const remove = () => run('delete', () => api.deleteRide(ride.id), () => {
    setMode(null);
    notify(`Trajet supprimé`, 'green');
  });

  return (
    <article className={`ride tone-${st.tone}`} style={{ animationDelay: `${index * 60}ms` }}>
      <div className="ride-top">
        <div className="route">
          <div className="stop"><span className="dot" />{ride.fromCity}</div>
          <div className="line" />
          <div className="stop"><span className="dot end" />{ride.toCity}</div>
        </div>
        <div className="price">
          {money(ride.pricePerSeat)}
          <small>/ place</small>
        </div>
      </div>

      <div className="meta">
        <span className={`badge ${st.tone}`}><i className={`ti ${st.icon}`} /> {st.label}</span>
        <span><i className="ti ti-calendar-event" /> {dt(ride.departureDatetime)}</span>
        {v && <span><i className="ti ti-car" /> {v.brand} {v.model}</span>}
      </div>

      <div className="seats" aria-label={`${left} places libres sur ${total}`}>
        {Array.from({ length: total }).map((_, i) => (
          <i key={i} className={`ti ti-armchair ${i < left ? 'free' : 'taken'}`} />
        ))}
        <span>{left === 0 ? 'Complet' : `${left} place${left > 1 ? 's' : ''} libre${left > 1 ? 's' : ''} sur ${total}`}</span>
      </div>

      {ride.status === 'SUSPENDED' && (
        <div className="info amber">
          <i className="ti ti-alert-triangle" /> Trajet suspendu : un incident critique est ouvert. Il reprendra quand il sera résolu.
        </div>
      )}

      {ride.status === 'CANCELLED' && (
        <div className="info red">
          <i className="ti ti-circle-x" /> Annulé{ride.cancellationReason ? ` : ${ride.cancellationReason}` : ''}
          {ride.penaltyPoints > 0 && <> · pénalité <b>{ride.penaltyPoints} points</b></>}
        </div>
      )}

      {report?.type === 'cancel' && (
        <div className="info green stack">
          <span><i className="ti ti-receipt-refund" /> {report.message}</span>
          <span>
            {report.affectedBookings} réservation(s) touchée(s) · remboursement total <b>{money(report.totalRefund)}</b>
            {' '}· politique {report.policy}
          </span>
        </div>
      )}

      {report?.type === 'complete' && (
        <div className="info blue stack">
          <span><i className="ti ti-flag-check" /> Trajet terminé : {report.seatsBooked} place(s) sur {report.seatsTotal}
            {' '}({report.occupancyRate} % de remplissage)</span>
          <span>Revenu <b>{money(report.revenue)}</b> · {report.passengers} passager(s)
            {!report.passengerDataAvailable && ' · détail passagers indisponible'}</span>
        </div>
      )}

      {mode === 'cancel' && (
        <div className="confirm-box">
          <p><i className="ti ti-alert-triangle" /> Annuler ce trajet ?</p>
          <Preview departure={ride.departureDatetime} />
          <div className="inline-form" style={{ borderTop: 0, marginTop: 8, paddingTop: 0 }}>
            <label>Motif (facultatif)
              <input value={reason} onChange={(e) => setReason(e.target.value)} placeholder="Imprévu" maxLength={200} />
            </label>
          </div>
          <div className="row" style={{ marginTop: 10 }}>
            <button className="ghost" onClick={() => setMode(null)}>Garder</button>
            <button className="danger" onClick={cancel} disabled={busy === 'cancel'}>
              {busy === 'cancel' && <i className="ti ti-loader-2 spin" />} Oui, annuler
            </button>
          </div>
        </div>
      )}

      {mode === 'delete' && (
        <div className="confirm-box">
          <p><i className="ti ti-alert-triangle" /> Supprimer définitivement ce trajet ?</p>
          <div className="row">
            <button className="ghost" onClick={() => setMode(null)}>Garder</button>
            <button className="danger" onClick={remove} disabled={busy === 'delete'}>
              {busy === 'delete' && <i className="ti ti-loader-2 spin" />} Oui, supprimer
            </button>
          </div>
        </div>
      )}

      {mode === 'edit' && (
        <EditForm ride={ride} driverId={driverId} notify={notify}
          onDone={async () => { setMode(null); await reload(); }} onCancel={() => setMode(null)} />
      )}

      {!mode && (
        <div className="ride-actions wrap ride-foot">
          {bookable && (
            <button className="primary mini" onClick={start} disabled={!!busy}>
              <i className={`ti ${busy === 'start' ? 'ti-loader-2 spin' : 'ti-player-play'}`} /> Démarrer
            </button>
          )}
          {ride.status === 'STARTED' && (
            <button className="primary mini" onClick={complete} disabled={!!busy}>
              <i className={`ti ${busy === 'complete' ? 'ti-loader-2 spin' : 'ti-flag-check'}`} /> Terminer
            </button>
          )}
          {bookable && (
            <button className="ghost mini" onClick={() => setMode('edit')} disabled={!!busy}>
              <i className="ti ti-pencil" /> Modifier
            </button>
          )}
          {bookable && (
            <button className="ghost mini warn" onClick={() => setMode('cancel')} disabled={!!busy}>
              <i className="ti ti-circle-x" /> Annuler
            </button>
          )}
          {finished && (
            <button className="ghost mini warn" onClick={() => setMode('delete')} disabled={!!busy}>
              <i className="ti ti-trash" /> Supprimer
            </button>
          )}
        </div>
      )}
    </article>
  );
}

function Preview({ departure }) {
  const p = cancelPreview(departure);
  return (
    <div className={`info ${p.tone}`} style={{ marginTop: 0 }}>
      <i className="ti ti-info-circle" /> {p.text} Sans passager confirmé, il n’y a aucune pénalité.
    </div>
  );
}

function EditForm({ ride, driverId, notify, onDone, onCancel }) {
  const [f, setF] = useState({
    fromCity: ride.fromCity ?? '',
    toCity: ride.toCity ?? '',
    departure: toLocalInput(ride.departureDatetime),
    seatsTotal: ride.seatsTotal ?? 1,
    pricePerSeat: ride.pricePerSeat ?? '',
  });
  const [busy, setBusy] = useState(false);
  const set = (k, v) => setF((x) => ({ ...x, [k]: v }));

  async function submit(e) {
    e.preventDefault();
    // On n'envoie que ce qui a changé : Trajets verrouille ville, date et prix
    // dès qu'une réservation est confirmée.
    const changes = {};
    if (f.fromCity.trim() !== ride.fromCity) changes.fromCity = f.fromCity.trim();
    if (f.toCity.trim() !== ride.toCity) changes.toCity = f.toCity.trim();
    if (f.departure !== toLocalInput(ride.departureDatetime)) changes.departureDatetime = toApiDate(f.departure);
    if (Number(f.seatsTotal) !== ride.seatsTotal) changes.seatsTotal = Number(f.seatsTotal);
    if (Number(f.pricePerSeat) !== Number(ride.pricePerSeat)) changes.pricePerSeat = Number(f.pricePerSeat);
    if (Object.keys(changes).length === 0) {
      notify('Aucune modification à enregistrer', 'amber');
      return;
    }
    setBusy(true);
    try {
      await api.updateRide(driverId, ride.id, changes);
      notify(`Trajet modifié`, 'green');
      await onDone();
    } catch (err) {
      notify(err.message, 'red');
    } finally {
      setBusy(false);
    }
  }

  return (
    <form className="inline-form" onSubmit={submit}>
      <div className="info amber" style={{ marginTop: 0, marginBottom: 12 }}>
        <i className="ti ti-lock" /> Dès qu’une réservation est confirmée, la ville, la date et le prix sont verrouillés.
      </div>
      <div className="form-grid">
        <label>Départ<input required value={f.fromCity} onChange={(e) => set('fromCity', e.target.value)} /></label>
        <label>Arrivée<input required value={f.toCity} onChange={(e) => set('toCity', e.target.value)} /></label>
        <label>Date et heure
          <input type="datetime-local" required value={f.departure} onChange={(e) => set('departure', e.target.value)} />
        </label>
        <label>Places
          <input type="number" min="1" required value={f.seatsTotal} onChange={(e) => set('seatsTotal', e.target.value)} />
        </label>
        <label>Prix / place (DT)
          <input type="number" min="0.5" step="0.5" required value={f.pricePerSeat} onChange={(e) => set('pricePerSeat', e.target.value)} />
        </label>
      </div>
      <div className="form-actions">
        <button type="button" className="ghost mini" onClick={onCancel}>Annuler</button>
        <button className="primary mini" disabled={busy}>
          <i className={`ti ${busy ? 'ti-loader-2 spin' : 'ti-device-floppy'}`} /> Enregistrer
        </button>
      </div>
    </form>
  );
}

import { useCallback, useEffect, useState } from 'react';
import { api } from '../api.js';
import { OUTCOMES, RIDE_STATUS, dt, pts } from '../format.js';
import { nameOf } from '../people.js';

// Trajets auxquels l'utilisateur a participé (alimentés par BookingConfirmed) + règlement des points.
export default function Participations({ userId, history, notify, reload }) {
  const [items, setItems] = useState(undefined);
  const [error, setError] = useState(null);

  const load = useCallback(async () => {
    try {
      const list = await api.participations(userId);
      const rides = await Promise.all(list.map((p) => api.ride(p.rideId).catch(() => null)));
      const merged = list.map((p, i) => ({ ...p, ride: rides[i] }));
      merged.sort((a, b) => new Date(b.ride?.departureDatetime ?? 0) - new Date(a.ride?.departureDatetime ?? 0));
      setItems(merged);
      setError(null);
    } catch (e) {
      setError(e.message);
    }
  }, [userId]);

  useEffect(() => { setItems(undefined); load(); }, [load]);

  if (error) {
    return <div className="alert"><i className="ti ti-plug-connected-x" /> {error} — le Gateway et Fidélité sont-ils démarrés ?</div>;
  }
  if (items === undefined) {
    return <div className="empty"><i className="ti ti-loader-2 spin" /><h3>Chargement…</h3></div>;
  }
  if (items.length === 0) {
    return (
        <div className="empty">
          <i className="ti ti-road-off" />
          <h3>Aucun trajet enregistré</h3>
          <p>Un trajet apparaît ici dès qu’une réservation y est confirmée (événement BookingConfirmed).</p>
          <button className="ghost" onClick={load}><i className="ti ti-refresh" /> Rafraîchir</button>
        </div>
    );
  }

  return (
      <>
        <div className="filters">
          <button className="refresh" onClick={load} aria-label="Rafraîchir"><i className="ti ti-refresh" /></button>
        </div>
        <div className="grid">
          {items.map((p, i) => (
              <ParticipationCard
                  key={p.id} p={p} index={i} userId={userId} history={history}
                  notify={notify} reload={async () => { await Promise.all([load(), reload()]); }}
              />
          ))}
        </div>
      </>
  );
}

function ParticipationCard({ p, index, userId, history, notify, reload }) {
  const [busy, setBusy] = useState(false);
  const [result, setResult] = useState(null);
  const r = p.ride;
  const st = r ? (RIDE_STATUS[r.status] ?? { label: r.status, tone: 'gray' }) : null;
  const received = history.find((h) => h.type === 'RIDE_COMPLETED' && String(h.rideId) === String(p.rideId));
  const done = r?.status === 'COMPLETED';

  async function settle() {
    setBusy(true);
    try {
      const res = await api.settleRide(p.rideId);
      setResult(res);
      notify(res.totalPointsAwarded > 0 ? `Trajet réglé · ${res.totalPointsAwarded} points distribués` : 'Trajet déjà réglé', 'green');
      await reload();
    } catch (e) {
      // 409 : trajet non terminé / aucun passager ; 404 : trajet inconnu ; 503 : Trajets ou Avis indisponible
      notify(e.message, 'red');
    } finally {
      setBusy(false);
    }
  }

  return (
      <article className="ride" style={{ animationDelay: `${index * 60}ms` }}>
        <div className="ride-top">
          <div className="route">
            <div className="stop"><span className="dot" />{r?.fromCity ?? 'Trajet'}</div>
            <div className="line" />
            <div className="stop"><span className="dot end" />{r?.toCity ?? String(p.rideId).slice(0, 8) + '…'}</div>
          </div>
          <div className="col-end">
          <span className={`badge ${p.role === 'DRIVER' ? 'blue' : 'green'}`}>
            <i className={`ti ${p.role === 'DRIVER' ? 'ti-steering-wheel' : 'ti-user'}`} /> {p.role === 'DRIVER' ? 'Conducteur' : 'Passager'}
          </span>
            {st && <span className={`badge ${st.tone}`}>{st.label}</span>}
          </div>
        </div>

        <div className="meta">
          <span><i className="ti ti-calendar" /> {r ? dt(r.departureDatetime) : 'Détails indisponibles'}</span>
        </div>

        {received ? (
            <div className="info green"><i className="ti ti-circle-check" /> Points reçus pour ce trajet : <b>{pts(received.points)}</b></div>
        ) : (
            <div className="ride-actions reward-foot">
              <span className="muted">{done ? 'Les points sont réglés automatiquement ; si rien n’est arrivé, réglez-les ici' : 'Les points arrivent automatiquement quand le trajet est terminé'}</span>
              <button className="primary" onClick={settle} disabled={busy || (r && !done)}>
                {busy ? <i className="ti ti-loader-2 spin" /> : <i className="ti ti-coins" />} Régler maintenant
              </button>
            </div>
        )}

        {result && (
            <div className="inline-form">
              <table className="entries">
                <thead>
                <tr><th>Participant</th><th>Base</th><th>Rôle</th><th>Réputation</th><th>Total</th></tr>
                </thead>
                <tbody>
                {result.entries.map((e) => {
                  const o = OUTCOMES[e.outcome] ?? { label: e.outcome, tone: 'gray' };
                  return (
                      <tr key={e.userId} title={e.reason ?? ''}>
                        <td>{e.userId === userId ? 'Vous' : nameOf(e.userId)}<br /><span className={`badge ${o.tone}`}>{o.label}</span></td>
                        <td>{e.basePoints}</td><td>{e.roleBonus}</td><td>{e.trustBonus}</td><td><b>{e.totalPoints}</b></td>
                      </tr>
                  );
                })}
                </tbody>
              </table>
              {result.entries.some((e) => e.reason && e.outcome === 'SKIPPED') && (
                  <p className="muted small">{result.entries.find((e) => e.outcome === 'SKIPPED').reason}</p>
              )}
            </div>
        )}
      </article>
  );
}
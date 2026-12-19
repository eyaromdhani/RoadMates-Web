import { useEffect, useState } from 'react';
import { api } from '../api.js';
import { dt, hour, money } from '../format.js';

const HIDDEN = ['CANCELLED', 'COMPLETED', 'STARTED'];

export default function RideSearch({ passengerId, notify, onBooked }) {
  const [from, setFrom] = useState('');
  const [to, setTo] = useState('');
  const [rides, setRides] = useState(null);
  const [error, setError] = useState(null);
  const [loading, setLoading] = useState(false);

  async function search(e) {
    e?.preventDefault();
    setLoading(true);
    try {
      const list = await api.rides(from.trim(), to.trim());
      setRides(list.filter((r) => !HIDDEN.includes(r.status))
        .sort((a, b) => new Date(a.departureDatetime) - new Date(b.departureDatetime)));
      setError(null);
    } catch (err) {
      setError(err.message);
      setRides([]);
    } finally {
      setLoading(false);
    }
  }

  useEffect(() => { search(); }, []); // eslint-disable-line react-hooks/exhaustive-deps

  return (
    <>
      <form className="search" onSubmit={search}>
        <div className="field">
          <i className="ti ti-map-pin" />
          <input placeholder="Départ (Tunis)" value={from} onChange={(e) => setFrom(e.target.value)} />
        </div>
        <button type="button" className="swap" aria-label="Inverser" onClick={() => { setFrom(to); setTo(from); }}>
          <i className="ti ti-arrows-exchange" />
        </button>
        <div className="field">
          <i className="ti ti-flag" />
          <input placeholder="Arrivée (Sousse)" value={to} onChange={(e) => setTo(e.target.value)} />
        </div>
        <button className="primary" disabled={loading}>
          <i className={`ti ${loading ? 'ti-loader-2 spin' : 'ti-search'}`} /> Rechercher
        </button>
      </form>

      {error && <div className="alert"><i className="ti ti-plug-connected-x" /> {error} — le Gateway et Trajets sont-ils démarrés ?</div>}

      {rides && rides.length === 0 && !error && (
        <div className="empty">
          <i className="ti ti-road-off" />
          <h3>Aucun trajet trouvé</h3>
          <p>Essayez une autre ville, ou laissez les champs vides pour tout voir.</p>
        </div>
      )}

      <div className="grid">
        {rides?.map((r, i) => (
          <RideCard key={r.id} ride={r} index={i} passengerId={passengerId} notify={notify} onBooked={onBooked} />
        ))}
      </div>
    </>
  );
}

function RideCard({ ride, index, passengerId, notify, onBooked }) {
  const total = ride.seatsTotal ?? 0;
  const left = ride.seatsAvailable ?? total;
  const full = left <= 0 || ride.status === 'FULL';
  const suspended = ride.status === 'SUSPENDED';
  const [seats, setSeats] = useState(1);
  const [busy, setBusy] = useState(false);
  const [trust, setTrust] = useState(null);

  useEffect(() => {
    if (!ride.driverId) return;
    api.trustScore(ride.driverId).then(setTrust).catch(() => setTrust(null));
  }, [ride.driverId]);

  async function act() {
    setBusy(true);
    try {
      if (full) {
        const w = await api.joinWaitlist(ride.id, passengerId, seats);
        notify(`Inscrit en liste d'attente : position ${w.position} sur ${w.size}`, 'violet');
      } else {
        const b = await api.book(ride.id, passengerId, seats);
        notify(`Place bloquée (réservation #${b.id}) : confirmez avant ${hour(b.expiresAt)}`, 'green');
      }
      onBooked();
    } catch (e) {
      notify(e.message, 'red');
    } finally {
      setBusy(false);
    }
  }

  const v = ride.vehicle;
  return (
    <article className="ride" style={{ animationDelay: `${index * 60}ms` }}>
      <div className="ride-top">
        <div className="route">
          <div className="stop"><span className="dot" />{ride.fromCity}</div>
          <div className="line" />
          <div className="stop"><span className="dot end" />{ride.toCity}</div>
        </div>
        <div className="price">{money(ride.pricePerSeat)}<small>/ place</small></div>
      </div>

      <div className="meta">
        <span><i className="ti ti-calendar-event" /> {dt(ride.departureDatetime)}</span>
        {v && <span><i className="ti ti-car" /> {v.brand} {v.model}{v.color ? ` · ${v.color}` : ''}</span>}
        {trust && trust.reviewCount > 0 && (
          <span className="stars"><i className="ti ti-star" /> {Number(trust.averageRating).toFixed(1)} ({trust.reviewCount} avis)</span>
        )}
      </div>

      <div className="seats" aria-label={`${left} places libres sur ${total}`}>
        {Array.from({ length: total }).map((_, i) => (
          <i key={i} className={`ti ti-armchair ${i < left ? 'free' : 'taken'}`} />
        ))}
        <span>{full ? 'Complet' : `${left} place${left > 1 ? 's' : ''} libre${left > 1 ? 's' : ''}`}</span>
      </div>

      <div className="ride-actions">
        <div className="stepper">
          <button onClick={() => setSeats((s) => Math.max(1, s - 1))} aria-label="Moins">−</button>
          <span>{seats}</span>
          <button onClick={() => setSeats((s) => Math.min(full ? 4 : Math.max(1, left), s + 1))} aria-label="Plus">+</button>
        </div>
        {suspended ? (
          <span className="badge amber"><i className="ti ti-alert-triangle" /> Suspendu</span>
        ) : (
          <button className={full ? 'ghost' : 'primary'} onClick={act} disabled={busy}>
            {busy ? <i className="ti ti-loader-2 spin" /> : <i className={`ti ${full ? 'ti-list-numbers' : 'ti-ticket'}`} />}
            {full ? "Liste d'attente" : `Réserver · ${money(seats * Number(ride.pricePerSeat ?? 0))}`}
          </button>
        )}
      </div>
    </article>
  );
}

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
  // Données parfois incomplètes (anciens trajets de test) : si on ne connaît pas les places,
  // on laisse Reservation décider au lieu d'afficher « Complet » à tort.
  const total = ride.seatsTotal ?? null;
  const left = ride.seatsAvailable ?? total;
  const known = left !== null && left !== undefined;
  const full = ride.status === 'FULL' || (known && left <= 0);
  const price = ride.pricePerSeat !== null && ride.pricePerSeat !== undefined ? Number(ride.pricePerSeat) : null;
  // Sans nombre de places ou sans prix, Reservation refuse la réservation : on ne propose pas le bouton
  const incomplete = total === null || price === null;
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
      // Trajets dit « complet » mais Reservation a encore des places : on réserve directement
      if (full && /pas complet/i.test(e.message)) {
        try {
          const b = await api.book(ride.id, passengerId, seats);
          notify(`Il restait une place : réservation #${b.id} bloquée`, 'green');
          onBooked();
        } catch (e2) {
          notify(e2.message, 'red');
        }
      } else {
        notify(e.message, 'red');
      }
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
        <div className="price">
          {price !== null ? money(price) : <span className="price-na">Prix à confirmer</span>}
          <small>/ place</small>
        </div>
      </div>

      <div className="meta">
        <span><i className="ti ti-calendar-event" /> {dt(ride.departureDatetime)}</span>
        {v && <span><i className="ti ti-car" /> {v.brand} {v.model}{v.color ? ` · ${v.color}` : ''}</span>}
        {trust && trust.reviewCount > 0 && (
          <span className="stars"><i className="ti ti-star" /> {Number(trust.averageRating).toFixed(1)} ({trust.reviewCount} avis)</span>
        )}
      </div>

      <div className="seats" aria-label={`${left} places libres sur ${total}`}>
        {Array.from({ length: total ?? 0 }).map((_, i) => (
          <i key={i} className={`ti ti-armchair ${i < left ? 'free' : 'taken'}`} />
        ))}
        <span>
          {full ? 'Complet'
            : known ? `${left} place${left > 1 ? 's' : ''} libre${left > 1 ? 's' : ''}`
              : 'Places à vérifier'}
        </span>
      </div>

      <div className="ride-actions">
        <div className="stepper">
          <button onClick={() => setSeats((s) => Math.max(1, s - 1))} aria-label="Moins">−</button>
          <span>{seats}</span>
          <button onClick={() => setSeats((s) => Math.min(full || !known ? 4 : Math.max(1, left), s + 1))} aria-label="Plus">+</button>
        </div>
        {incomplete ? (
          <span className="badge gray" title="Places ou prix manquants dans Trajets">
            <i className="ti ti-info-circle" /> Trajet incomplet
          </span>
        ) : suspended ? (
          <span className="badge amber"><i className="ti ti-alert-triangle" /> Suspendu</span>
        ) : (
          <button className={full ? 'ghost' : 'primary'} onClick={act} disabled={busy}>
            {busy ? <i className="ti ti-loader-2 spin" /> : <i className={`ti ${full ? 'ti-list-numbers' : 'ti-ticket'}`} />}
            {full ? "Liste d'attente" : price !== null ? `Réserver · ${money(seats * price)}` : 'Réserver'}
          </button>
        )}
      </div>
    </article>
  );
}

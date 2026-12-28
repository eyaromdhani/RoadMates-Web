import { useState, type FormEvent } from 'react';
import { ridesService } from '../../services/ridesService';
import type { RankedRide } from '../../types/avis';
import { formatDateTime, formatUserName } from '../../utils/format';
import { TrustBadge } from '../shared/Badges';
import RideReliabilityCard from '../shared/RideReliabilityCard';

export default function RankedSearchScreen() {
  const [departure, setDeparture] = useState('');
  const [arrival, setArrival] = useState('');
  const [seats, setSeats] = useState(1);
  const [minScore, setMinScore] = useState('');

  const [results, setResults] = useState<RankedRide[]>([]);
  const [searched, setSearched] = useState(false);
  const [loading, setLoading] = useState(false);
  const [error, setError] = useState<string | null>(null);
  const [expandedRideId, setExpandedRideId] = useState<string | null>(null);

  const handleSearch = async (e: FormEvent) => {
    e.preventDefault();
    if (!departure.trim() || !arrival.trim()) return;

    setLoading(true);
    setError(null);
    setSearched(true);
    try {
      const parsedMin = minScore.trim() !== '' ? Number(minScore) : undefined;
      const list = await ridesService.searchRanked({
        departure: departure.trim(),
        arrival: arrival.trim(),
        seats: Math.max(1, seats),
        minScore: parsedMin !== undefined && !Number.isNaN(parsedMin) ? parsedMin : undefined,
      });
      list.sort((a, b) => (b.driverScore ?? -1) - (a.driverScore ?? -1));
      setResults(list);
    } catch (err) {
      setResults([]);
      setError(err instanceof Error ? err.message : 'Erreur lors de la recherche');
    } finally {
      setLoading(false);
    }
  };

  return (
    <div className="stack">
      <section className="card">
        <form onSubmit={handleSearch} className="form-row">
          <div className="form-group">
            <label htmlFor="search-dep">Ville de départ *</label>
            <input
              id="search-dep"
              className="input"
              value={departure}
              onChange={(e) => setDeparture(e.target.value)}
              placeholder="Ex. Tunis"
              required
            />
          </div>

          <div className="form-group">
            <label htmlFor="search-arr">Ville d'arrivée *</label>
            <input
              id="search-arr"
              className="input"
              value={arrival}
              onChange={(e) => setArrival(e.target.value)}
              placeholder="Ex. Sousse"
              required
            />
          </div>

          <div className="form-group" style={{ maxWidth: 120, minWidth: 100 }}>
            <label htmlFor="search-seats">Places</label>
            <input
              id="search-seats"
              type="number"
              min={1}
              max={8}
              className="input"
              value={seats}
              onChange={(e) => setSeats(Number(e.target.value) || 1)}
            />
          </div>

          <div className="form-group" style={{ maxWidth: 160, minWidth: 130 }}>
            <label htmlFor="search-min-score">Score min (/100)</label>
            <input
              id="search-min-score"
              type="number"
              min={0}
              max={100}
              className="input"
              value={minScore}
              onChange={(e) => setMinScore(e.target.value)}
              placeholder="Facultatif"
            />
          </div>

          <button type="submit" className="primary" disabled={loading || !departure.trim() || !arrival.trim()}>
            {loading ? <i className="ti ti-loader-2 spin" /> : <i className="ti ti-search" />}
            Rechercher
          </button>
        </form>
      </section>

      {error && (
        <div className="alert" role="alert">
          <i className="ti ti-alert-circle" />
          <span>{error}</span>
        </div>
      )}

      {loading ? (
        <div className="loading-box">
          <i className="ti ti-loader-2 spin" />
          <p>Recherche et classement des trajets par réputation…</p>
        </div>
      ) : !searched ? (
        <div className="empty">
          <i className="ti ti-route" />
          <h3>Recherchez un trajet fiable</h3>
          <p>Les trajets disponibles sont automatiquement classés du meilleur score de confiance au plus faible.</p>
        </div>
      ) : results.length === 0 && !error ? (
        <div className="empty">
          <i className="ti ti-mood-empty" />
          <h3>Aucun trajet trouvé</h3>
          <p>Essayez d'élargir vos villes, de réduire le nombre de places ou d'abaisser le score minimum.</p>
        </div>
      ) : (
        <>
          <div className="muted" style={{ marginTop: 6 }}>
            {results.length} trajet{results.length > 1 ? 's' : ''} trouvé{results.length > 1 ? 's' : ''} (triés par score décroissant)
          </div>
          <div className="grid">
            {results.map((ride) => (
              <article key={ride.rideId} className="card stack">
                <div className="row-between">
                  <strong>{ride.departure} → {ride.arrival}</strong>
                  <strong style={{ color: 'var(--brand)', fontSize: 18 }}>
                    {ride.price != null ? `${ride.price} DT` : '—'}
                  </strong>
                </div>

                <div className="muted">
                  <i className="ti ti-calendar" /> {formatDateTime(ride.departAt)} ·{' '}
                  <strong>{ride.seatsLeft}</strong> place{ride.seatsLeft > 1 ? 's' : ''} restante{ride.seatsLeft > 1 ? 's' : ''}
                </div>

                <div className="row-between" style={{ paddingTop: 10, borderTop: '1px solid var(--line)' }}>
                  <div className="stack" style={{ gap: 4 }}>
                    <span className="muted">
                      Conducteur : <strong>{formatUserName(ride.driverId)}</strong>
                    </span>
                    <div className="row-gap">
                      <TrustBadge level={ride.level} />
                      <span className="muted">
                        {ride.driverScore !== null ? `${Math.round(ride.driverScore)}/100` : 'Non noté'} ({ride.reviewCount} avis)
                      </span>
                    </div>
                  </div>
                  <button
                    type="button"
                    className="ghost sm"
                    onClick={() => setExpandedRideId(expandedRideId === ride.rideId ? null : ride.rideId)}
                  >
                    <i className="ti ti-shield-check" />
                    {expandedRideId === ride.rideId ? 'Masquer fiabilité' : 'Voir fiabilité'}
                  </button>
                </div>

                {ride.vehicle && (
                  <div className="muted" style={{ fontSize: 13 }}>
                    <i className="ti ti-car" /> {ride.vehicle.brand} {ride.vehicle.model} ({ride.vehicle.color}) ·{' '}
                    <span className="mono">{ride.vehicle.plateNumber}</span>
                  </div>
                )}

                {expandedRideId === ride.rideId && (
                  <div style={{ marginTop: 8 }}>
                    <RideReliabilityCard rideId={ride.rideId} compact />
                  </div>
                )}
              </article>
            ))}
          </div>
        </>
      )}
    </div>
  );
}

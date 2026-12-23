import { useEffect, useState } from 'react';
import { ridesService } from '../../services/ridesService';
import type { RideReliability } from '../../types/avis';
import { formatDateTime, formatUserName } from '../../utils/format';
import { TrustBadge } from './Badges';
import { StarDisplay } from './StarRating';

export interface RideReliabilityCardProps {
  rideId: string;
  compact?: boolean;
}

/**
 * Composant réutilisable affichant la fiabilité d'un trajet (conducteur, score, niveau, véhicule).
 * Peut être intégré directement dans les pages de trajet des autres microservices.
 */
export default function RideReliabilityCard({ rideId, compact = false }: RideReliabilityCardProps) {
  const [data, setData] = useState<RideReliability | null>(null);
  const [loading, setLoading] = useState(false);
  const [error, setError] = useState<string | null>(null);

  useEffect(() => {
    const trimmed = rideId.trim();
    if (!trimmed) {
      setData(null);
      setError(null);
      return;
    }

    let cancelled = false;
    setLoading(true);
    setError(null);

    ridesService
      .getReliability(trimmed)
      .then((res) => {
        if (!cancelled) setData(res);
      })
      .catch((err: unknown) => {
        if (!cancelled) {
          setData(null);
          setError(err instanceof Error ? err.message : 'Impossible de charger la fiabilité du trajet');
        }
      })
      .finally(() => {
        if (!cancelled) setLoading(false);
      });

    return () => {
      cancelled = true;
    };
  }, [rideId]);

  if (!rideId.trim()) return null;

  if (loading) {
    return (
      <div className="card">
        <div className="row-gap muted">
          <i className="ti ti-loader-2 spin" />
          <span>Chargement de la fiabilité du trajet…</span>
        </div>
      </div>
    );
  }

  if (error) {
    return (
      <div className="alert" role="alert">
        <i className="ti ti-alert-circle" />
        <span>{error}</span>
      </div>
    );
  }

  if (!data) return null;

  return (
    <article className="card" aria-label={`Fiabilité du trajet ${data.rideId}`}>
      <div className="row-between">
        <div>
          <div className="row-gap">
            <strong>{data.fromCity || 'Départ'} → {data.toCity || 'Arrivée'}</strong>
            {data.rideStatus && <span className="badge gray">{data.rideStatus}</span>}
          </div>
          {!compact && (
            <div className="muted" style={{ marginTop: 4 }}>
              Départ {formatDateTime(data.departure)}
            </div>
          )}
        </div>
        <TrustBadge level={data.level} />
      </div>

      <div className="row-between" style={{ marginTop: 14, paddingTop: 12, borderTop: '1px solid var(--line)' }}>
        <div className="stack" style={{ gap: 4 }}>
          <span className="muted">
            <i className="ti ti-steering-wheel" /> Conducteur : <strong>{formatUserName(data.driverId)}</strong>
          </span>
          <div className="row-gap">
            {data.trustScore !== null ? (
              <>
                <strong>{Math.round(data.trustScore)} / 100</strong>
                {data.averageRating !== null && <StarDisplay value={data.averageRating} />}
                <span className="muted">({data.reviewCount} avis)</span>
              </>
            ) : (
              <span className="muted">Aucun avis pour l'instant (profil nouveau)</span>
            )}
          </div>
        </div>

        {data.vehicle && (
          <div className="muted" style={{ textAlign: 'right' }}>
            <div>
              <i className="ti ti-car" /> <strong>{data.vehicle.brand} {data.vehicle.model}</strong>
            </div>
            <div>
              {data.vehicle.color} · <span className="mono">{data.vehicle.plateNumber}</span> · {data.vehicle.seatsCount} places
            </div>
          </div>
        )}
      </div>
    </article>
  );
}

import { useState, type FormEvent } from 'react';
import { reviewsService } from '../../services/reviewsService';
import type { Review } from '../../types/avis';
import { formatAdminUser, formatDateTime } from '../../utils/format';
import RideReliabilityCard from '../shared/RideReliabilityCard';
import { StarDisplay } from '../shared/StarRating';

export default function RideReliabilityScreen() {
  const [inputRideId, setInputRideId] = useState('');
  const [activeRideId, setActiveRideId] = useState('');
  const [rideReviews, setRideReviews] = useState<Review[]>([]);
  const [loadingReviews, setLoadingReviews] = useState(false);

  const handleInspect = async (e: FormEvent) => {
    e.preventDefault();
    const id = inputRideId.trim();
    if (!id) return;
    setActiveRideId(id);
    setLoadingReviews(true);
    try {
      const list = await reviewsService.getByRide(id);
      setRideReviews(list);
    } catch {
      setRideReviews([]);
    } finally {
      setLoadingReviews(false);
    }
  };

  return (
    <div className="stack">
      <section className="card">
        <form onSubmit={handleInspect} className="form-row">
          <div className="form-group">
            <label htmlFor="inspect-ride-id">Identifiant du trajet (rideId)</label>
            <input
              id="inspect-ride-id"
              className="input"
              value={inputRideId}
              onChange={(e) => setInputRideId(e.target.value)}
              placeholder="ID numérique du trajet (ex. 1, 2, 3…)"
              required
            />
          </div>
          <button type="submit" className="primary" disabled={!inputRideId.trim()}>
            <i className="ti ti-shield-search" /> Vérifier la fiabilité
          </button>
        </form>
      </section>

      {!activeRideId ? (
        <div className="empty">
          <i className="ti ti-shield-check" />
          <h3>Inspectez la fiabilité d'un trajet</h3>
          <p>
            Saisissez un <span className="mono">rideId</span> pour afficher le conducteur, son score de confiance,
            son véhicule et les avis associés.
          </p>
        </div>
      ) : (
        <>
          <RideReliabilityCard rideId={activeRideId} />

          <h3 className="section-title">Avis liés à ce trajet ({rideReviews.length})</h3>
          {loadingReviews ? (
            <div className="loading-box">
              <i className="ti ti-loader-2 spin" />
              <p>Chargement des avis du trajet…</p>
            </div>
          ) : rideReviews.length === 0 ? (
            <div className="empty">
              <i className="ti ti-message" />
              <h3>Aucun avis pour ce trajet</h3>
              <p>Aucun utilisateur n'a encore publié d'avis sur ce trajet.</p>
            </div>
          ) : (
            <div className="grid">
              {rideReviews.map((rev) => (
                <article key={rev.id} className="card stack">
                  <div className="row-between">
                    <StarDisplay value={rev.rating} />
                    <span className="muted">{formatDateTime(rev.createdAt)}</span>
                  </div>
                  <div className="muted" style={{ fontSize: 13 }}>
                    De <strong>{formatAdminUser(rev.reviewerId)}</strong> vers <strong>{formatAdminUser(rev.revieweeId)}</strong>
                  </div>
                  <p style={{ margin: 0 }}>{rev.comment || <em className="muted">Sans commentaire</em>}</p>
                </article>
              ))}
            </div>
          )}
        </>
      )}
    </div>
  );
}

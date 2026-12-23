import { useCallback, useEffect, useState, type CSSProperties } from 'react';
import { reviewsService } from '../../services/reviewsService';
import { computeTrustLevel, trustScoreService } from '../../services/trustScoreService';
import type { Review, TrustScore } from '../../types/avis';
import { formatDateTime, formatUserName } from '../../utils/format';
import { TrustBadge } from '../shared/Badges';
import { StarDisplay } from '../shared/StarRating';

export default function ReputationScreen({ userId }: { userId: string }) {
  const [score, setScore] = useState<TrustScore | null>(null);
  const [reviews, setReviews] = useState<Review[]>([]);
  const [loading, setLoading] = useState(false);
  const [error, setError] = useState<string | null>(null);

  const loadReputation = useCallback(async () => {
    if (!userId.trim()) return;
    setLoading(true);
    setError(null);
    try {
      const [ts, list] = await Promise.all([
        trustScoreService.getByUserId(userId.trim()),
        reviewsService.getByReviewee(userId.trim()),
      ]);
      list.sort((a, b) => new Date(b.createdAt).getTime() - new Date(a.createdAt).getTime());
      setScore(ts);
      setReviews(list);
    } catch (err) {
      setError(err instanceof Error ? err.message : 'Impossible de charger la réputation');
    } finally {
      setLoading(false);
    }
  }, [userId]);

  useEffect(() => {
    loadReputation();
  }, [loadReputation]);

  if (!userId.trim()) {
    return (
      <div className="empty">
        <i className="ti ti-user-question" />
        <h3>Identifiant utilisateur requis</h3>
        <p>Saisissez un identifiant utilisateur pour consulter sa réputation et ses avis reçus.</p>
      </div>
    );
  }

  const level = computeTrustLevel(score);
  const pct = score ? Math.min(100, Math.max(0, Math.round(score.score))) : 0;

  return (
    <div className="stack">
      <div className="row-between">
        <div>
          <h2 className="section-title" style={{ marginTop: 0 }}>Ma réputation</h2>
          <p className="muted">Score de confiance calculé à partir des avis reçus (pondération bayésienne et récence).</p>
        </div>
        <button type="button" className="ghost sm" onClick={loadReputation} disabled={loading}>
          <i className={`ti ti-refresh ${loading ? 'spin' : ''}`} /> Actualiser
        </button>
      </div>

      {error && (
        <div className="alert" role="alert">
          <i className="ti ti-alert-circle" />
          <span>{error}</span>
        </div>
      )}

      {loading && !score && reviews.length === 0 ? (
        <div className="loading-box">
          <i className="ti ti-loader-2 spin" />
          <p>Chargement de la réputation…</p>
        </div>
      ) : (
        <section className="card">
          <div className="gauge-wrap">
            <div className="gauge-circle" style={{ '--pct': pct } as CSSProperties} aria-label={`Score ${pct} sur 100`}>
              <div className="gauge-inner">
                <strong>{score ? pct : '—'}</strong>
                <span>/ 100</span>
              </div>
            </div>

            <div className="stack" style={{ gap: 8, flex: 1 }}>
              <div className="row-gap">
                <TrustBadge level={level} />
                <strong>{formatUserName(userId)}</strong>
              </div>

              {score && score.reviewCount > 0 ? (
                <div className="row-gap">
                  <StarDisplay value={score.rawAverageRating ?? score.averageRating} />
                  <strong>{(score.rawAverageRating ?? score.averageRating).toFixed(2)} / 5</strong>
                  <span className="muted">
                    ({score.reviewCount} avis · mis à jour le {formatDateTime(score.updatedAt)})
                  </span>
                </div>
              ) : (
                <p className="muted" style={{ margin: 0 }}>
                  NOUVEAU, aucun avis pour l'instant.
                </p>
              )}
            </div>
          </div>
        </section>
      )}

      <h3 className="section-title">Avis reçus ({reviews.length})</h3>

      {reviews.length === 0 && !loading ? (
        <div className="empty">
          <i className="ti ti-award" />
          <h3>Aucun avis reçu</h3>
          <p>Dès qu'un passager ou un conducteur vous évaluera, ses commentaires apparaîtront ici.</p>
        </div>
      ) : (
        <div className="grid">
          {reviews.map((rev) => (
            <article key={rev.id} className="card stack">
              <div className="row-between">
                <StarDisplay value={rev.rating} />
                <span className="muted">{formatDateTime(rev.createdAt)}</span>
              </div>
              <div className="muted" style={{ fontSize: 13 }}>
                Avis laissé par <strong>{formatUserName(rev.reviewerId)}</strong>
              </div>
              <p style={{ margin: 0, fontSize: 14 }}>
                {rev.comment ? rev.comment : <em className="muted">Aucun commentaire laissé</em>}
              </p>
            </article>
          ))}
        </div>
      )}
    </div>
  );
}

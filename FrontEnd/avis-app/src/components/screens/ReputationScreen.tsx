import { useCallback, useEffect, useState, type CSSProperties, type FormEvent } from 'react';
import { dashboardService } from '../../services/dashboardService';
import { reviewsService } from '../../services/reviewsService';
import { computeTrustLevel, trustScoreService } from '../../services/trustScoreService';
import type { DriverDashboard, Review, TrustScore } from '../../types/avis';
import { formatDateTime, formatPercent, formatUserName } from '../../utils/format';
import { TrustBadge } from '../shared/Badges';
import { StarDisplay } from '../shared/StarRating';

const UUID_REGEX = /^[0-9a-f]{8}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{12}$/i;

export default function ReputationScreen({
  userId,
  notify,
}: {
  userId: string;
  notify: (text: string, tone?: 'green' | 'red' | 'amber') => void;
}) {
  const [score, setScore] = useState<TrustScore | null>(null);
  const [reviews, setReviews] = useState<Review[]>([]);
  const [dashboard, setDashboard] = useState<DriverDashboard | null>(null);
  const [loading, setLoading] = useState(false);
  const [error, setError] = useState<string | null>(null);

  // F2 : contestation d'un avis reçu
  const [reportingReview, setReportingReview] = useState<Review | null>(null);
  const [reportReason, setReportReason] = useState('');
  const [reportingBusy, setReportingBusy] = useState(false);

  const loadProfile = useCallback(async () => {
    const trimmed = userId.trim();
    if (!trimmed) return;

    setLoading(true);
    setError(null);
    try {
      const [ts, list, dash] = await Promise.all([
        trustScoreService.getByUserId(trimmed),
        reviewsService.getByReviewee(trimmed),
        UUID_REGEX.test(trimmed)
          ? dashboardService.getDriverDashboard(trimmed).catch(() => null)
          : Promise.resolve(null),
      ]);
      list.sort((a, b) => new Date(b.createdAt).getTime() - new Date(a.createdAt).getTime());
      setScore(ts);
      setReviews(list);
      setDashboard(dash);
    } catch (err) {
      setError(err instanceof Error ? err.message : 'Impossible de charger la réputation');
    } finally {
      setLoading(false);
    }
  }, [userId]);

  useEffect(() => {
    loadProfile();
  }, [loadProfile]);

  if (!userId.trim()) {
    return (
      <div className="empty">
        <i className="ti ti-user-question" />
        <h3>Utilisateur requis</h3>
        <p>Sélectionnez un utilisateur dans la barre supérieure pour consulter sa réputation et son activité.</p>
      </div>
    );
  }

  const level = computeTrustLevel(score);
  const pct = score ? Math.min(100, Math.max(0, Math.round(score.score))) : 0;

  // Fallback si rawAverageRating vaut 0 sur un document créé avant la mise à jour backend
  const displayedAverage = (() => {
    if (!score || score.reviewCount === 0) return 0;
    if (score.rawAverageRating && score.rawAverageRating > 0) return score.rawAverageRating;
    if (reviews.length > 0) {
      return reviews.reduce((sum, r) => sum + r.rating, 0) / reviews.length;
    }
    return score.averageRating;
  })();

  const flaggedCount = dashboard ? dashboard.rides.filter((r) => r.flagged).length : 0;

  const handleReportSubmit = async (e: FormEvent) => {
    e.preventDefault();
    if (!reportingReview || !reportReason.trim()) return;
    setReportingBusy(true);
    try {
      await reviewsService.report(reportingReview.id, userId.trim(), reportReason.trim());
      notify('Avis contesté : il est exclu du score et l’auteur a été notifié.', 'green');
      setReportingReview(null);
      setReportReason('');
      await loadProfile();
    } catch (err) {
      notify(err instanceof Error ? err.message : 'Impossible de contester cet avis', 'red');
    } finally {
      setReportingBusy(false);
    }
  };

  return (
    <div className="stack">
      <div className="row-between">
        <div>
          <h2 className="section-title" style={{ marginTop: 0 }}>
            Profil de {formatUserName(userId)}
          </h2>
          <p className="muted">Score de confiance, avis reçus et suivi des trajets publiés.</p>
        </div>
        <button type="button" className="ghost sm" onClick={loadProfile} disabled={loading}>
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
          <p>Chargement du profil et de la réputation…</p>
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
                  <StarDisplay value={displayedAverage} />
                  <strong>{displayedAverage.toFixed(2)} / 5</strong>
                  <span className="muted">
                    ({score.reviewCount} avis · mis à jour le {formatDateTime(score.updatedAt)})
                  </span>
                </div>
              ) : (
                <p className="muted" style={{ margin: 0 }}>
                  Nouveau membre, aucun avis reçu pour l'instant.
                </p>
              )}
            </div>
          </div>
        </section>
      )}

      {/* Section activité conducteur (uniquement si l'utilisateur a publié des trajets) */}
      {dashboard && dashboard.totalRides > 0 && (
        <>
          <h3 className="section-title">Activité en tant que conducteur</h3>
          <div className="kpi-grid">
            <div className="kpi">
              <div className="kpi-label">Trajets publiés</div>
              <div className="kpi-value">{dashboard.totalRides}</div>
              <div className="kpi-sub">Total des trajets</div>
            </div>

            <div className="kpi">
              <div className="kpi-label">Remplissage global</div>
              <div className="kpi-value">{formatPercent(dashboard.globalFillRate)}</div>
              <div className="kpi-sub">
                <div className="bar-track" style={{ marginTop: 6 }}>
                  <div
                    className="bar-fill"
                    style={{
                      width: `${Math.min(
                        100,
                        dashboard.globalFillRate <= 1 ? dashboard.globalFillRate * 100 : dashboard.globalFillRate,
                      )}%`,
                    }}
                  />
                </div>
              </div>
            </div>

            <div className="kpi">
              <div className="kpi-label">Avis sur vos trajets</div>
              <div className="kpi-value">{dashboard.totalReviews}</div>
              <div className="kpi-sub">Évaluations reçues</div>
            </div>

            <div className="kpi">
              <div className="kpi-label">Trajets signalés</div>
              <div className="kpi-value" style={{ color: flaggedCount > 0 ? 'var(--red)' : 'var(--green)' }}>
                {flaggedCount}
              </div>
              <div className="kpi-sub">Note moyenne &lt; 3 / 5</div>
            </div>
          </div>

          <section className="card">
            <h4 style={{ marginTop: 0, marginBottom: 8 }}>Détail par trajet ({dashboard.rides.length})</h4>
            <div className="table-wrap">
              <table>
                <thead>
                  <tr>
                    <th>Trajet</th>
                    <th>Départ</th>
                    <th>Remplissage</th>
                    <th>Note moyenne</th>
                    <th>État</th>
                  </tr>
                </thead>
                <tbody>
                  {dashboard.rides.map((ride) => {
                    const fillPct = ride.fillRate <= 1 ? Math.round(ride.fillRate * 100) : Math.round(ride.fillRate);
                    return (
                      <tr key={ride.rideId} className={ride.flagged ? 'flagged-row' : undefined}>
                        <td>
                          <strong>{ride.fromCity} → {ride.toCity}</strong>
                        </td>
                        <td>{formatDateTime(ride.departure)}</td>
                        <td style={{ minWidth: 160 }}>
                          <div className="row-between" style={{ fontSize: 12, marginBottom: 4 }}>
                            <span>{ride.seatsBooked} / {ride.seatsTotal} places</span>
                            <strong>{fillPct} %</strong>
                          </div>
                          <div className="bar-track">
                            <div className={`bar-fill ${ride.flagged ? 'warn' : ''}`} style={{ width: `${Math.min(100, fillPct)}%` }} />
                          </div>
                        </td>
                        <td>
                          {ride.averageRating !== null ? (
                            <span>
                              <strong>{ride.averageRating.toFixed(1)}</strong> / 5 ({ride.reviewCount} avis)
                            </span>
                          ) : (
                            <span className="muted">Aucun avis</span>
                          )}
                        </td>
                        <td>
                          {ride.flagged ? (
                            <span className="badge red">
                              <i className="ti ti-flag" /> Signalé
                            </span>
                          ) : (
                            <span className="badge green">
                              <i className="ti ti-check" /> Normal
                            </span>
                          )}
                        </td>
                      </tr>
                    );
                  })}
                </tbody>
              </table>
            </div>
          </section>
        </>
      )}

      <h3 className="section-title">Avis reçus ({reviews.length})</h3>

      {reviews.length === 0 && !loading ? (
        <div className="empty">
          <i className="ti ti-award" />
          <h3>Aucun avis reçu</h3>
          <p>Dès qu'un utilisateur vous évaluera après un trajet, ses commentaires apparaîtront ici.</p>
        </div>
      ) : (
        <div className="grid">
          {reviews.map((rev) => (
            <article key={rev.id} className="card stack">
              <div className="row-between">
                <div className="row-gap">
                  <StarDisplay value={rev.rating} />
                  {rev.reported && (
                    <span className="badge amber">
                      <i className="ti ti-flag" /> Contesté
                    </span>
                  )}
                </div>
                <span className="muted">{formatDateTime(rev.createdAt)}</span>
              </div>
              <div className="muted" style={{ fontSize: 13 }}>
                Avis laissé par <strong>{formatUserName(rev.reviewerId)}</strong>
              </div>
              <p style={{ margin: 0, fontSize: 14 }}>
                {rev.comment ? rev.comment : <em className="muted">Aucun commentaire laissé</em>}
              </p>
              {rev.reported && rev.reportReason && (
                <div className="muted" style={{ fontSize: 12 }}>
                  Motif : {rev.reportReason}
                </div>
              )}
              {!rev.reported && (
                <div style={{ marginTop: 'auto', paddingTop: 6 }}>
                  <button
                    type="button"
                    className="ghost sm"
                    onClick={() => {
                      setReportingReview(rev);
                      setReportReason('');
                    }}
                  >
                    <i className="ti ti-flag" /> Contester cet avis
                  </button>
                </div>
              )}
            </article>
          ))}
        </div>
      )}

      {reportingReview && (
        <div className="modal-backdrop" role="dialog" aria-modal="true" aria-labelledby="report-modal-title">
          <div className="modal">
            <div className="modal-head">
              <h2 id="report-modal-title">Contester cet avis</h2>
              <button
                type="button"
                className="ghost sm"
                onClick={() => setReportingReview(null)}
                disabled={reportingBusy}
                aria-label="Fermer"
              >
                <i className="ti ti-x" />
              </button>
            </div>
            <form onSubmit={handleReportSubmit} className="stack">
              <p className="muted" style={{ margin: 0, fontSize: 13 }}>
                L'avis sera temporairement exclu de votre score de confiance et son auteur recevra une notification.
              </p>
              <div className="form-group">
                <label htmlFor="report-reason">Motif de contestation *</label>
                <textarea
                  id="report-reason"
                  className="textarea"
                  value={reportReason}
                  onChange={(e) => setReportReason(e.target.value)}
                  placeholder="Ex. Commentaire abusif, erreur de trajet…"
                  required
                  disabled={reportingBusy}
                />
              </div>
              <div className="modal-actions">
                <button
                  type="button"
                  className="ghost"
                  onClick={() => setReportingReview(null)}
                  disabled={reportingBusy}
                >
                  Annuler
                </button>
                <button type="submit" className="primary" disabled={reportingBusy || !reportReason.trim()}>
                  {reportingBusy && <i className="ti ti-loader-2 spin" />}
                  Envoyer la contestation
                </button>
              </div>
            </form>
          </div>
        </div>
      )}
    </div>
  );
}

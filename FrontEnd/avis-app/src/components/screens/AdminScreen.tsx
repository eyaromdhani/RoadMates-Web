import { useCallback, useEffect, useState, type FormEvent } from 'react';
import { reviewRightsService } from '../../services/reviewRightsService';
import { reviewsService } from '../../services/reviewsService';
import { ridesService } from '../../services/ridesService';
import { computeTrustLevel, trustScoreService } from '../../services/trustScoreService';
import type {
  MaintenanceResult,
  Review,
  ReviewRight,
  RideReminderSummary,
  RideReviewClosure,
  RightStatus,
  TrustScore,
} from '../../types/avis';
import { formatAdminUser, formatDateTime } from '../../utils/format';
import { StatusBadge, TrustBadge } from '../shared/Badges';
import ConfirmModal from '../shared/ConfirmModal';
import { StarDisplay } from '../shared/StarRating';
import RideReliabilityScreen from './RideReliabilityScreen';

type ConfirmTarget =
  | { kind: 'right'; id: string }
  | { kind: 'review'; id: string }
  | { kind: 'score'; id: string }
  | { kind: 'approve-report'; id: string };

type AdminSection = 'actions' | 'moderation' | 'rights' | 'scores-reviews' | 'reliability';

const STATUS_OPTIONS: RightStatus[] = ['PENDING', 'USED', 'EXPIRED', 'CANCELLED'];

export default function AdminScreen({
  notify,
}: {
  notify: (text: string, tone?: 'green' | 'red' | 'amber') => void;
}) {
  const [section, setSection] = useState<AdminSection>('actions');

  // (a) Création depuis bookingId
  const [bookingId, setBookingId] = useState('');
  const [creatingRights, setCreatingRights] = useState(false);
  const [createdRights, setCreatedRights] = useState<ReviewRight[]>([]);

  // (b) Maintenance
  const [runningMaint, setRunningMaint] = useState(false);
  const [maintResult, setMaintResult] = useState<MaintenanceResult | null>(null);

  // F3 : Clôture d'un trajet + F4 : Relance des avis en attente
  const [closureRideId, setClosureRideId] = useState('');
  const [closingRide, setClosingRide] = useState(false);
  const [closureResult, setClosureResult] = useState<RideReviewClosure | null>(null);

  const [remindRideId, setRemindRideId] = useState('');
  const [remindingRide, setRemindingRide] = useState(false);
  const [remindResult, setRemindResult] = useState<RideReminderSummary | null>(null);

  // (c) Tous les droits + filtre
  const [statusFilter, setStatusFilter] = useState<'ALL' | RightStatus>('ALL');
  const [allRights, setAllRights] = useState<ReviewRight[]>([]);
  const [loadingRights, setLoadingRights] = useState(false);

  // (d) Tous les avis, tous les scores & modération
  const [allReviews, setAllReviews] = useState<Review[]>([]);
  const [reportedReviews, setReportedReviews] = useState<Review[]>([]);
  const [allScores, setAllScores] = useState<TrustScore[]>([]);
  const [loadingData, setLoadingData] = useState(false);
  const [error, setError] = useState<string | null>(null);

  // Confirmation destructive
  const [confirmTarget, setConfirmTarget] = useState<ConfirmTarget | null>(null);
  const [confirmBusy, setConfirmBusy] = useState(false);
  const [recalcUserId, setRecalcUserId] = useState<string | null>(null);
  const [resolvingId, setResolvingId] = useState<string | null>(null);

  const loadRights = useCallback(async (filter: 'ALL' | RightStatus) => {
    setLoadingRights(true);
    try {
      const list =
        filter === 'ALL'
          ? await reviewRightsService.getAll(0, 100)
          : await reviewRightsService.getByStatus(filter);
      setAllRights(list);
    } catch (err) {
      setError(err instanceof Error ? err.message : 'Erreur chargement des droits');
    } finally {
      setLoadingRights(false);
    }
  }, []);

  const loadReviewsAndScores = useCallback(async () => {
    setLoadingData(true);
    try {
      const [reviews, reported, scores] = await Promise.all([
        reviewsService.getAll(0, 100),
        reviewsService.getReported(),
        trustScoreService.getAll(),
      ]);
      setAllReviews(reviews);
      setReportedReviews(reported);
      setAllScores(scores);
    } catch (err) {
      setError(err instanceof Error ? err.message : 'Erreur chargement des avis / scores');
    } finally {
      setLoadingData(false);
    }
  }, []);

  useEffect(() => {
    loadRights(statusFilter);
  }, [loadRights, statusFilter]);

  useEffect(() => {
    loadReviewsAndScores();
  }, [loadReviewsAndScores]);

  const handleCreateFromBooking = async (e: FormEvent) => {
    e.preventDefault();
    const id = bookingId.trim();
    if (!id) return;
    setCreatingRights(true);
    setError(null);
    try {
      const rights = await reviewRightsService.createFromBooking(id);
      setCreatedRights(rights);
      setBookingId('');
      notify(`${rights.length} droits d'avis générés pour la réservation ${id}.`, 'green');
      await loadRights(statusFilter);
    } catch (err) {
      notify(err instanceof Error ? err.message : 'Impossible de générer les droits', 'red');
    } finally {
      setCreatingRights(false);
    }
  };

  const handleRunMaintenance = async () => {
    setRunningMaint(true);
    try {
      const res = await reviewRightsService.runMaintenance();
      setMaintResult(res);
      notify('Maintenance des droits exécutée.', 'green');
      await loadRights(statusFilter);
    } catch (err) {
      notify(err instanceof Error ? err.message : 'Échec de la maintenance', 'red');
    } finally {
      setRunningMaint(false);
    }
  };

  const handleCloseRideReviews = async (e: FormEvent) => {
    e.preventDefault();
    const id = closureRideId.trim();
    if (!id) return;
    setClosingRide(true);
    try {
      const res = await ridesService.closeReviews(id);
      setClosureResult(res);
      notify(`${res.rightsCreated} droit(s) créé(s), ${res.notificationsSent} notification(s) envoyée(s).`, 'green');
      await loadRights(statusFilter);
    } catch (err) {
      notify(err instanceof Error ? err.message : 'Impossible de clôturer ce trajet', 'red');
    } finally {
      setClosingRide(false);
    }
  };

  const handleRemindPendingRide = async (e: FormEvent) => {
    e.preventDefault();
    const id = remindRideId.trim();
    if (!id) return;
    setRemindingRide(true);
    try {
      const res = await ridesService.remindPending(id);
      setRemindResult(res);
      notify(`${res.remindedCount} relance(s) envoyée(s), ${res.cancelledRights} droit(s) annulé(s).`, 'green');
      await loadRights(statusFilter);
    } catch (err) {
      notify(err instanceof Error ? err.message : 'Impossible de relancer les avis', 'red');
    } finally {
      setRemindingRide(false);
    }
  };

  const handleStatusChange = async (id: string, status: RightStatus) => {
    try {
      await reviewRightsService.updateStatus(id, status);
      notify(`Statut du droit mis à jour vers ${status}.`, 'green');
      await loadRights(statusFilter);
    } catch (err) {
      notify(err instanceof Error ? err.message : 'Erreur changement de statut', 'red');
    }
  };

  const handleRecalculate = async (userId: string) => {
    setRecalcUserId(userId);
    try {
      await trustScoreService.recalculate(userId);
      notify(`Score de ${formatAdminUser(userId)} recalculé.`, 'green');
      await loadReviewsAndScores();
    } catch (err) {
      notify(err instanceof Error ? err.message : 'Erreur lors du recalcul', 'red');
    } finally {
      setRecalcUserId(null);
    }
  };

  const handleRejectReport = async (id: string) => {
    setResolvingId(id);
    try {
      await reviewsService.resolveReport(id, false);
      notify('Contestation refusée : l’avis a été rétabli et les utilisateurs notifiés.', 'green');
      await loadReviewsAndScores();
    } catch (err) {
      notify(err instanceof Error ? err.message : 'Erreur lors du rétablissement', 'red');
    } finally {
      setResolvingId(null);
    }
  };

  const executeDelete = async () => {
    if (!confirmTarget) return;
    setConfirmBusy(true);
    try {
      if (confirmTarget.kind === 'right') {
        await reviewRightsService.remove(confirmTarget.id);
        notify('Droit d’avis supprimé.', 'green');
        await loadRights(statusFilter);
      } else if (confirmTarget.kind === 'review') {
        await reviewsService.remove(confirmTarget.id);
        notify('Avis supprimé et score recalculé.', 'green');
        await loadReviewsAndScores();
      } else if (confirmTarget.kind === 'approve-report') {
        await reviewsService.resolveReport(confirmTarget.id, true);
        notify('Contestation validée : avis supprimé et utilisateurs notifiés.', 'green');
        await loadReviewsAndScores();
      } else {
        await trustScoreService.remove(confirmTarget.id);
        notify('Score de confiance supprimé.', 'green');
        await loadReviewsAndScores();
      }
      setConfirmTarget(null);
    } catch (err) {
      notify(err instanceof Error ? err.message : 'Suppression impossible', 'red');
    } finally {
      setConfirmBusy(false);
    }
  };

  return (
    <div className="stack">
      <div className="card row-between" style={{ padding: '12px 16px' }}>
        <div className="tabs" role="tablist" aria-label="Sections d'administration">
          <button
            type="button"
            role="tab"
            aria-selected={section === 'actions'}
            className={section === 'actions' ? 'admin-tab on' : ''}
            onClick={() => setSection('actions')}
          >
            <i className="ti ti-bolt" /> Actions & Maintenance
          </button>
          <button
            type="button"
            role="tab"
            aria-selected={section === 'moderation'}
            className={section === 'moderation' ? 'admin-tab on' : ''}
            onClick={() => setSection('moderation')}
          >
            <i className="ti ti-flag" /> Modération
            {reportedReviews.length > 0 && <span className="count" style={{ background: 'var(--red)' }}>{reportedReviews.length}</span>}
          </button>
          <button
            type="button"
            role="tab"
            aria-selected={section === 'rights'}
            className={section === 'rights' ? 'admin-tab on' : ''}
            onClick={() => setSection('rights')}
          >
            <i className="ti ti-ticket" /> Droits d'avis ({allRights.length})
          </button>
          <button
            type="button"
            role="tab"
            aria-selected={section === 'scores-reviews'}
            className={section === 'scores-reviews' ? 'admin-tab on' : ''}
            onClick={() => setSection('scores-reviews')}
          >
            <i className="ti ti-database" /> Scores & Avis ({allScores.length} / {allReviews.length})
          </button>
          <button
            type="button"
            role="tab"
            aria-selected={section === 'reliability'}
            className={section === 'reliability' ? 'admin-tab on' : ''}
            onClick={() => setSection('reliability')}
          >
            <i className="ti ti-shield-check" /> Test Fiabilité trajet
          </button>
        </div>
        <span className="badge violet">
          <i className="ti ti-shield-lock" /> Outil Admin
        </span>
      </div>

      {error && (
        <div className="alert" role="alert">
          <i className="ti ti-alert-circle" />
          <span>{error}</span>
        </div>
      )}

      {section === 'actions' && (
        <div className="grid">
          <section className="card stack">
            <h3 style={{ margin: 0 }}>Créer des droits depuis une réservation</h3>
            <p className="muted" style={{ margin: 0 }}>
              Interroge le microservice Réservation et génère les 2 droits d'avis si le statut est <span className="mono">TERMINEE</span>.
            </p>
            <form onSubmit={handleCreateFromBooking} className="form-row">
              <div className="form-group">
                <label htmlFor="admin-booking-id">Identifiant de réservation (bookingId)</label>
                <input
                  id="admin-booking-id"
                  className="input"
                  value={bookingId}
                  onChange={(e) => setBookingId(e.target.value)}
                  placeholder="Ex. 1, 2…"
                  required
                />
              </div>
              <button type="submit" className="primary" disabled={creatingRights || !bookingId.trim()}>
                {creatingRights && <i className="ti ti-loader-2 spin" />}
                Générer les 2 droits
              </button>
            </form>

            {createdRights.length > 0 && (
              <div className="stack" style={{ gap: 8 }}>
                <strong style={{ fontSize: 13 }}>Droits créés :</strong>
                {createdRights.map((r) => (
                  <div key={r.id} className="row-between" style={{ fontSize: 13, padding: 8, background: 'var(--bg)', borderRadius: 8 }}>
                    <span>
                      <strong>{formatAdminUser(r.reviewerId)}</strong> → <strong>{formatAdminUser(r.revieweeId)}</strong>
                    </span>
                    <StatusBadge status={r.status} />
                  </div>
                ))}
              </div>
            )}
          </section>

          <section className="card stack">
            <h3 style={{ margin: 0 }}>Maintenance des droits</h3>
            <p className="muted" style={{ margin: 0 }}>
              Passe les droits dépassés à <span className="mono">EXPIRED</span> et publie les rappels RabbitMQ en attente.
            </p>
            <div>
              <button type="button" className="secondary" onClick={handleRunMaintenance} disabled={runningMaint}>
                {runningMaint ? <i className="ti ti-loader-2 spin" /> : <i className="ti ti-player-play" />}
                Lancer la maintenance
              </button>
            </div>
            {maintResult && (
              <div className="row-gap" style={{ background: 'var(--bg)', padding: 10, borderRadius: 8 }}>
                {Object.entries(maintResult).map(([k, v]) => (
                  <span key={k} className="badge violet">
                    {k} : {v}
                  </span>
                ))}
              </div>
            )}
          </section>

          <section className="card stack">
            <h3 style={{ margin: 0 }}>F3 · Clôturer les avis d'un trajet terminé</h3>
            <p className="muted" style={{ margin: 0 }}>
              Vérifie le trajet (Trajets), récupère les passagers (Réservation), crée tous les droits et notifie chaque participant (Notification).
            </p>
            <form onSubmit={handleCloseRideReviews} className="form-row">
              <div className="form-group">
                <label htmlFor="admin-close-ride-id">Identifiant du trajet (rideId)</label>
                <input
                  id="admin-close-ride-id"
                  className="input"
                  value={closureRideId}
                  onChange={(e) => setClosureRideId(e.target.value)}
                  placeholder="Ex. 1, 2, 3…"
                  required
                />
              </div>
              <button type="submit" className="primary" disabled={closingRide || !closureRideId.trim()}>
                {closingRide && <i className="ti ti-loader-2 spin" />}
                Clôturer & notifier
              </button>
            </form>
            {closureResult && (
              <div className="row-gap" style={{ background: 'var(--bg)', padding: 10, borderRadius: 8 }}>
                <span className="badge green">Droits créés : {closureResult.rightsCreated}</span>
                <span className="badge blue">Notifications : {closureResult.notificationsSent}</span>
              </div>
            )}
          </section>

          <section className="card stack">
            <h3 style={{ margin: 0 }}>F4 · Relancer les avis en attente d'un trajet</h3>
            <p className="muted" style={{ margin: 0 }}>
              Synchronise avec Réservation (annule si besoin), puis envoie une relance ciblée via Notification.
            </p>
            <form onSubmit={handleRemindPendingRide} className="form-row">
              <div className="form-group">
                <label htmlFor="admin-remind-ride-id">Identifiant du trajet (rideId)</label>
                <input
                  id="admin-remind-ride-id"
                  className="input"
                  value={remindRideId}
                  onChange={(e) => setRemindRideId(e.target.value)}
                  placeholder="Ex. 1, 2, 3…"
                  required
                />
              </div>
              <button type="submit" className="secondary" disabled={remindingRide || !remindRideId.trim()}>
                {remindingRide && <i className="ti ti-loader-2 spin" />}
                Relancer les participants
              </button>
            </form>
            {remindResult && (
              <div className="row-gap" style={{ background: 'var(--bg)', padding: 10, borderRadius: 8 }}>
                <span className="badge violet">Vérifiés : {remindResult.pendingChecked}</span>
                <span className="badge green">Relancés : {remindResult.remindedCount}</span>
                <span className="badge red">Annulés : {remindResult.cancelledRights}</span>
              </div>
            )}
          </section>
        </div>
      )}

      {section === 'moderation' && (
        <section className="card stack">
          <div className="row-between">
            <div>
              <h3 style={{ margin: 0 }}>Avis contestés en attente de décision ({reportedReviews.length})</h3>
              <p className="muted" style={{ margin: '4px 0 0' }}>
                Validez une contestation (l'avis est supprimé) ou refusez-la (l'avis est rétabli dans le score).
              </p>
            </div>
            <button type="button" className="ghost sm" onClick={loadReviewsAndScores} disabled={loadingData}>
              <i className={`ti ti-refresh ${loadingData ? 'spin' : ''}`} /> Actualiser
            </button>
          </div>

          {reportedReviews.length === 0 ? (
            <div className="empty">
              <i className="ti ti-shield-check" />
              <h3>Aucun avis contesté</h3>
              <p>Tous les signalements ont été traités.</p>
            </div>
          ) : (
            <div className="grid">
              {reportedReviews.map((rev) => (
                <article key={rev.id} className="card stack" style={{ borderColor: '#f5b7b1' }}>
                  <div className="row-between">
                    <StarDisplay value={rev.rating} />
                    <span className="badge red">
                      <i className="ti ti-flag" /> Contesté
                    </span>
                  </div>

                  <div style={{ fontSize: 13 }}>
                    <div>
                      <span className="muted">Auteur : </span>
                      <strong>{formatAdminUser(rev.reviewerId)}</strong>
                    </div>
                    <div>
                      <span className="muted">Évalué : </span>
                      <strong>{formatAdminUser(rev.revieweeId)}</strong>
                    </div>
                    <div>
                      <span className="muted">Trajet : </span>
                      <span className="mono">{rev.rideId}</span>
                    </div>
                  </div>

                  <p style={{ margin: 0, fontSize: 14 }}>
                    {rev.comment || <em className="muted">Aucun commentaire</em>}
                  </p>

                  <div style={{ background: 'var(--red-bg)', color: 'var(--red)', padding: 10, borderRadius: 8, fontSize: 13 }}>
                    <strong>Motif :</strong> {rev.reportReason || '—'}
                    {rev.reportedAt && <div className="muted" style={{ fontSize: 11, marginTop: 2 }}>Signalé le {formatDateTime(rev.reportedAt)}</div>}
                  </div>

                  <div className="row-gap" style={{ marginTop: 'auto' }}>
                    <button
                      type="button"
                      className="danger sm"
                      disabled={resolvingId === rev.id}
                      onClick={() => setConfirmTarget({ kind: 'approve-report', id: rev.id })}
                    >
                      <i className="ti ti-trash" /> Valider (supprimer)
                    </button>
                    <button
                      type="button"
                      className="secondary sm"
                      disabled={resolvingId === rev.id}
                      onClick={() => handleRejectReport(rev.id)}
                    >
                      {resolvingId === rev.id ? <i className="ti ti-loader-2 spin" /> : <i className="ti ti-check" />}
                      Refuser (rétablir)
                    </button>
                  </div>
                </article>
              ))}
            </div>
          )}
        </section>
      )}

      {section === 'rights' && (
        <section className="card">
          <div className="row-between">
            <h3 style={{ margin: 0 }}>Tous les droits d'avis ({allRights.length})</h3>
            <div className="row-gap">
              <label htmlFor="admin-status-filter" className="muted">Statut :</label>
              <select
                id="admin-status-filter"
                className="select"
                style={{ width: 'auto' }}
                value={statusFilter}
                onChange={(e) => setStatusFilter(e.target.value as 'ALL' | RightStatus)}
              >
                <option value="ALL">Tous</option>
                {STATUS_OPTIONS.map((s) => (
                  <option key={s} value={s}>{s}</option>
                ))}
              </select>
            </div>
          </div>

          {loadingRights ? (
            <div className="loading-box"><i className="ti ti-loader-2 spin" /></div>
          ) : allRights.length === 0 ? (
            <p className="muted">Aucun droit trouvé pour ce filtre.</p>
          ) : (
            <div className="table-wrap">
              <table>
                <thead>
                  <tr>
                    <th>Trajet</th>
                    <th>Auteur → Évalué</th>
                    <th>Expiration</th>
                    <th>Statut</th>
                    <th>Actions</th>
                  </tr>
                </thead>
                <tbody>
                  {allRights.map((r) => (
                    <tr key={r.id}>
                      <td className="mono">{r.rideId}</td>
                      <td>
                        <strong>{formatAdminUser(r.reviewerId)}</strong>
                        <span className="muted"> → </span>
                        <strong>{formatAdminUser(r.revieweeId)}</strong>
                      </td>
                      <td>{formatDateTime(r.expiresAt)}</td>
                      <td><StatusBadge status={r.status} /></td>
                      <td>
                        <div className="row-gap">
                          <select
                            aria-label={`Changer le statut du droit ${r.id}`}
                            className="select"
                            style={{ width: 'auto', padding: '4px 8px', fontSize: 13 }}
                            value={r.status}
                            onChange={(e) => handleStatusChange(r.id, e.target.value as RightStatus)}
                          >
                            {STATUS_OPTIONS.map((s) => (
                              <option key={s} value={s}>{s}</option>
                            ))}
                          </select>
                          <button
                            type="button"
                            className="danger sm"
                            aria-label={`Supprimer le droit ${r.id}`}
                            onClick={() => setConfirmTarget({ kind: 'right', id: r.id })}
                          >
                            <i className="ti ti-trash" />
                          </button>
                        </div>
                      </td>
                    </tr>
                  ))}
                </tbody>
              </table>
            </div>
          )}
        </section>
      )}

      {section === 'scores-reviews' && (
        <div className="stack">
          <section className="card">
            <div className="row-between">
              <h3 style={{ margin: 0 }}>Scores de confiance ({allScores.length})</h3>
              <button type="button" className="ghost sm" onClick={loadReviewsAndScores} disabled={loadingData}>
                <i className={`ti ti-refresh ${loadingData ? 'spin' : ''}`} /> Actualiser
              </button>
            </div>
            {allScores.length === 0 ? (
              <p className="muted">Aucun score enregistré.</p>
            ) : (
              <div className="table-wrap">
                <table>
                  <thead>
                    <tr>
                      <th>Utilisateur</th>
                      <th>Score</th>
                      <th>Niveau</th>
                      <th>Moyenne (avis)</th>
                      <th>Actions</th>
                    </tr>
                  </thead>
                  <tbody>
                    {allScores.map((s) => {
                      const avg = s.rawAverageRating && s.rawAverageRating > 0 ? s.rawAverageRating : s.averageRating;
                      return (
                        <tr key={s.userId}>
                          <td><strong>{formatAdminUser(s.userId)}</strong></td>
                          <td><strong>{Math.round(s.score)} / 100</strong></td>
                          <td><TrustBadge level={computeTrustLevel(s)} /></td>
                          <td>{avg.toFixed(2)} / 5 ({s.reviewCount})</td>
                          <td>
                            <div className="row-gap">
                              <button
                                type="button"
                                className="ghost sm"
                                disabled={recalcUserId === s.userId}
                                onClick={() => handleRecalculate(s.userId)}
                              >
                                <i className={`ti ti-refresh ${recalcUserId === s.userId ? 'spin' : ''}`} /> Recalculer
                              </button>
                              <button
                                type="button"
                                className="danger sm"
                                aria-label={`Supprimer le score de ${s.userId}`}
                                onClick={() => setConfirmTarget({ kind: 'score', id: s.userId })}
                              >
                                <i className="ti ti-trash" />
                              </button>
                            </div>
                          </td>
                        </tr>
                      );
                    })}
                  </tbody>
                </table>
              </div>
            )}
          </section>

          <section className="card">
            <h3 style={{ margin: 0 }}>Tous les avis ({allReviews.length})</h3>
            {allReviews.length === 0 ? (
              <p className="muted">Aucun avis enregistré.</p>
            ) : (
              <div className="table-wrap">
                <table>
                  <thead>
                    <tr>
                      <th>Trajet</th>
                      <th>Auteur → Évalué</th>
                      <th>Note</th>
                      <th>Commentaire</th>
                      <th>Action</th>
                    </tr>
                  </thead>
                  <tbody>
                    {allReviews.map((rev) => (
                      <tr key={rev.id}>
                        <td className="mono">{rev.rideId}</td>
                        <td>
                          <strong>{formatAdminUser(rev.reviewerId)}</strong>
                          <span className="muted"> → </span>
                          <strong>{formatAdminUser(rev.revieweeId)}</strong>
                        </td>
                        <td><StarDisplay value={rev.rating} /></td>
                        <td>{rev.comment || <span className="muted">—</span>}</td>
                        <td>
                          <button
                            type="button"
                            className="danger sm"
                            aria-label={`Supprimer l'avis ${rev.id}`}
                            onClick={() => setConfirmTarget({ kind: 'review', id: rev.id })}
                          >
                            <i className="ti ti-trash" />
                          </button>
                        </td>
                      </tr>
                    ))}
                  </tbody>
                </table>
              </div>
            )}
          </section>
        </div>
      )}

      {section === 'reliability' && (
        <section className="card stack">
          <div>
            <h3 style={{ margin: 0 }}>Tester le composant Fiabilité d'un trajet (RideReliabilityCard)</h3>
            <p className="muted" style={{ margin: '4px 0 0' }}>
              Saisissez un <strong>ID numérique de trajet existant dans Trajets</strong> (ex. <span className="mono">1</span>,{' '}
              <span className="mono">2</span>, <span className="mono">3</span>, <span className="mono">4</span>,{' '}
              <span className="mono">5</span>). Les trajets fictifs créés uniquement en base Avis (ex.{' '}
              <span className="mono">ride-sousse-tunis-107</span>) n'existent pas dans le MS Trajets.
            </p>
          </div>
          <RideReliabilityScreen />
        </section>
      )}

      <ConfirmModal
        open={Boolean(confirmTarget)}
        title="Confirmer la suppression"
        message={
          confirmTarget?.kind === 'approve-report'
            ? "Valider cette contestation supprimera définitivement l'avis et notifiera les deux utilisateurs."
            : confirmTarget?.kind === 'review'
            ? "Voulez-vous vraiment supprimer cet avis ? Le score de confiance de l'utilisateur évalué sera recalculé."
            : confirmTarget?.kind === 'right'
            ? "Voulez-vous vraiment supprimer ce droit d'avis ?"
            : 'Voulez-vous vraiment supprimer ce score de confiance ?'
        }
        confirmLabel="Supprimer"
        busy={confirmBusy}
        onConfirm={executeDelete}
        onCancel={() => setConfirmTarget(null)}
      />
    </div>
  );
}

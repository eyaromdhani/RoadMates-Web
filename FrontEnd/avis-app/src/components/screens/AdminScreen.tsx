import { useCallback, useEffect, useState, type FormEvent } from 'react';
import { reviewRightsService } from '../../services/reviewRightsService';
import { reviewsService } from '../../services/reviewsService';
import { computeTrustLevel, trustScoreService } from '../../services/trustScoreService';
import type {
  MaintenanceResult,
  Review,
  ReviewRight,
  RightStatus,
  TrustScore,
} from '../../types/avis';
import { formatDateTime } from '../../utils/format';
import { StatusBadge, TrustBadge } from '../shared/Badges';
import ConfirmModal from '../shared/ConfirmModal';
import { StarDisplay } from '../shared/StarRating';
import RideReliabilityScreen from './RideReliabilityScreen';

type ConfirmTarget =
  | { kind: 'right'; id: string }
  | { kind: 'review'; id: string }
  | { kind: 'score'; id: string };

const STATUS_OPTIONS: RightStatus[] = ['PENDING', 'USED', 'EXPIRED', 'CANCELLED'];

export default function AdminScreen({
  notify,
}: {
  notify: (text: string, tone?: 'green' | 'red' | 'amber') => void;
}) {
  // (a) Création depuis bookingId
  const [bookingId, setBookingId] = useState('');
  const [creatingRights, setCreatingRights] = useState(false);
  const [createdRights, setCreatedRights] = useState<ReviewRight[]>([]);

  // (b) Maintenance
  const [runningMaint, setRunningMaint] = useState(false);
  const [maintResult, setMaintResult] = useState<MaintenanceResult | null>(null);

  // (c) Tous les droits + filtre
  const [statusFilter, setStatusFilter] = useState<'ALL' | RightStatus>('ALL');
  const [allRights, setAllRights] = useState<ReviewRight[]>([]);
  const [loadingRights, setLoadingRights] = useState(false);

  // (d) Tous les avis & tous les scores
  const [allReviews, setAllReviews] = useState<Review[]>([]);
  const [allScores, setAllScores] = useState<TrustScore[]>([]);
  const [loadingData, setLoadingData] = useState(false);
  const [error, setError] = useState<string | null>(null);

  // Confirmation destructive
  const [confirmTarget, setConfirmTarget] = useState<ConfirmTarget | null>(null);
  const [confirmBusy, setConfirmBusy] = useState(false);
  const [recalcUserId, setRecalcUserId] = useState<string | null>(null);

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
      const [reviews, scores] = await Promise.all([
        reviewsService.getAll(0, 100),
        trustScoreService.getAll(),
      ]);
      setAllReviews(reviews);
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
      notify(`Score de ${userId} recalculé.`, 'green');
      await loadReviewsAndScores();
    } catch (err) {
      notify(err instanceof Error ? err.message : 'Erreur lors du recalcul', 'red');
    } finally {
      setRecalcUserId(null);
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
      <div className="alert warn" style={{ margin: 0 }}>
        <i className="ti ti-shield-lock" />
        <span>
          <strong>Espace Administration & Démonstration</strong> — Outil technique séparé de l'espace utilisateur pour
          générer des droits, déclencher la maintenance et superviser l'ensemble des données.
        </span>
      </div>

      {error && (
        <div className="alert" role="alert">
          <i className="ti ti-alert-circle" />
          <span>{error}</span>
        </div>
      )}

      {/* (a) + (b) Actions rapides */}
      <div className="grid">
        <section className="card stack">
          <h3 style={{ margin: 0 }}>1. Créer des droits depuis une réservation</h3>
          <form onSubmit={handleCreateFromBooking} className="form-row">
            <div className="form-group">
              <label htmlFor="admin-booking-id">Identifiant de réservation (bookingId)</label>
              <input
                id="admin-booking-id"
                className="input"
                value={bookingId}
                onChange={(e) => setBookingId(e.target.value)}
                placeholder="Ex. ID d'une réservation TERMINEE"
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
                    <strong className="mono">{r.reviewerId}</strong> → <strong className="mono">{r.revieweeId}</strong>
                  </span>
                  <StatusBadge status={r.status} />
                </div>
              ))}
            </div>
          )}
        </section>

        <section className="card stack">
          <h3 style={{ margin: 0 }}>2. Maintenance des droits</h3>
          <p className="muted" style={{ margin: 0 }}>
            Expire les droits dont la date limite est dépassée et envoie les rappels en attente.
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
      </div>

      {/* (c) Tous les droits */}
      <section className="card">
        <div className="row-between">
          <h3 style={{ margin: 0 }}>3. Tous les droits d'avis ({allRights.length})</h3>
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
                    <td className="mono">{r.reviewerId} → {r.revieweeId}</td>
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

      {/* (d) Tous les scores + tous les avis */}
      <section className="card">
        <div className="row-between">
          <h3 style={{ margin: 0 }}>4. Tous les scores de confiance ({allScores.length})</h3>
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
                {allScores.map((s) => (
                  <tr key={s.userId}>
                    <td className="mono">{s.userId}</td>
                    <td><strong>{Math.round(s.score)} / 100</strong></td>
                    <td><TrustBadge level={computeTrustLevel(s)} /></td>
                    <td>{s.averageRating.toFixed(2)} / 5 ({s.reviewCount})</td>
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
                ))}
              </tbody>
            </table>
          </div>
        )}
      </section>

      <section className="card">
        <h3 style={{ margin: 0 }}>5. Tous les avis ({allReviews.length})</h3>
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
                    <td className="mono">{rev.reviewerId} → {rev.revieweeId}</td>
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

      <section className="card stack">
        <h3 style={{ margin: 0 }}>6. Tester le composant Fiabilité d'un trajet (RideReliabilityCard)</h3>
        <p className="muted" style={{ margin: 0 }}>
          Outil d'intégration pour tester le composant réutilisable à partir d'un <span className="mono">rideId</span>.
        </p>
        <RideReliabilityScreen />
      </section>

      <ConfirmModal
        open={Boolean(confirmTarget)}
        title="Confirmer la suppression"
        message={
          confirmTarget?.kind === 'review'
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

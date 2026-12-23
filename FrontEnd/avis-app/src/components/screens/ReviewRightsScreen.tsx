import { useCallback, useEffect, useState, type FormEvent } from 'react';
import { ApiError } from '../../services/http';
import { reviewRightsService } from '../../services/reviewRightsService';
import { reviewsService } from '../../services/reviewsService';
import type { ReviewRight } from '../../types/avis';
import { formatDateTime, formatRemainingTime, formatUserName } from '../../utils/format';
import { StatusBadge } from '../shared/Badges';
import { StarRatingInput } from '../shared/StarRating';

interface ReviewRightsScreenProps {
  userId: string;
  notify: (text: string, tone?: 'green' | 'red' | 'amber') => void;
  onReviewSubmitted: () => void;
}

export default function ReviewRightsScreen({
  userId,
  notify,
  onReviewSubmitted,
}: ReviewRightsScreenProps) {
  const [rights, setRights] = useState<ReviewRight[]>([]);
  const [loading, setLoading] = useState(false);
  const [error, setError] = useState<string | null>(null);

  // État du formulaire d'avis (Écran 2)
  const [selectedRight, setSelectedRight] = useState<ReviewRight | null>(null);
  const [rating, setRating] = useState<number>(5);
  const [comment, setComment] = useState('');
  const [formError, setFormError] = useState<string | null>(null);
  const [submitting, setSubmitting] = useState(false);

  const loadRights = useCallback(async () => {
    if (!userId.trim()) return;
    setLoading(true);
    setError(null);
    try {
      const list = await reviewRightsService.getByReviewer(userId.trim());
      list.sort((a, b) => new Date(b.createdAt).getTime() - new Date(a.createdAt).getTime());
      setRights(list);
    } catch (err) {
      setError(err instanceof Error ? err.message : 'Erreur lors du chargement des droits');
    } finally {
      setLoading(false);
    }
  }, [userId]);

  useEffect(() => {
    loadRights();
  }, [loadRights]);

  const openReviewForm = (right: ReviewRight) => {
    setSelectedRight(right);
    setRating(5);
    setComment('');
    setFormError(null);
  };

  const handleSubmitReview = async (e: FormEvent) => {
    e.preventDefault();
    if (!selectedRight) return;

    if (rating < 1 || rating > 5) {
      setFormError('Veuillez sélectionner une note entre 1 et 5 étoiles.');
      return;
    }
    if (comment.trim().length > 500) {
      setFormError('Le commentaire ne doit pas dépasser 500 caractères.');
      return;
    }

    setSubmitting(true);
    setFormError(null);
    try {
      await reviewsService.create({
        rideId: selectedRight.rideId,
        reviewerId: selectedRight.reviewerId,
        revieweeId: selectedRight.revieweeId,
        rating,
        comment: comment.trim() || undefined,
      });
      notify('Avis publié avec succès ! Le score de confiance a été mis à jour.', 'green');
      setSelectedRight(null);
      await loadRights();
      onReviewSubmitted();
    } catch (err) {
      if (err instanceof ApiError) {
        if (err.status === 403) {
          setFormError('Accès refusé (403) : vous ne disposez pas du droit de laisser cet avis.');
        } else if (err.status === 409) {
          setFormError('Conflit (409) : ce droit d’avis a déjà été utilisé, expiré ou annulé.');
        } else if (err.status === 410) {
          setFormError('Délai dépassé (410) : ce droit d’avis vient d’expirer.');
        } else {
          setFormError(err.message);
        }
      } else {
        setFormError('Une erreur inattendue est survenue.');
      }
    } finally {
      setSubmitting(false);
    }
  };

  if (!userId.trim()) {
    return (
      <div className="empty">
        <i className="ti ti-user-question" />
        <h3>Identifiant utilisateur requis</h3>
        <p>Saisissez un identifiant utilisateur dans la barre supérieure pour consulter ses droits d'avis.</p>
      </div>
    );
  }

  return (
    <div>
      <div className="row-between">
        <div>
          <h2 className="section-title" style={{ marginTop: 0 }}>Mes droits d'avis</h2>
          <p className="muted">Seuls les droits au statut « En attente » permettent de déposer un avis.</p>
        </div>
        <button type="button" className="ghost sm" onClick={loadRights} disabled={loading}>
          <i className={`ti ti-refresh ${loading ? 'spin' : ''}`} /> Actualiser
        </button>
      </div>

      {error && (
        <div className="alert" role="alert">
          <i className="ti ti-alert-circle" />
          <span>{error}</span>
        </div>
      )}

      {loading && rights.length === 0 ? (
        <div className="loading-box">
          <i className="ti ti-loader-2 spin" />
          <p>Chargement de vos droits d'avis…</p>
        </div>
      ) : rights.length === 0 && !error ? (
        <div className="empty">
          <i className="ti ti-ticket-off" />
          <h3>Aucun droit d'avis pour cet utilisateur</h3>
          <p>Les droits d'avis sont générés automatiquement à la fin d'une réservation terminée.</p>
        </div>
      ) : (
        <div className="grid">
          {rights.map((right) => {
            const remaining = formatRemainingTime(right.expiresAt);
            const canReview = right.status === 'PENDING' && !remaining.expired;
            return (
              <article key={right.id} className="card stack">
                <div className="row-between">
                  <StatusBadge status={right.status} />
                  <span className="muted">{formatDateTime(right.createdAt)}</span>
                </div>

                <div className="stack" style={{ gap: 6, fontSize: 14 }}>
                  <div>
                    <span className="muted">Personne à évaluer : </span>
                    <strong>{formatUserName(right.revieweeId)}</strong>
                  </div>
                  <div className="muted">
                    <i className="ti ti-calendar" /> Expire le {formatDateTime(right.expiresAt)}
                    {right.status === 'PENDING' && (
                      <> · <strong style={{ color: remaining.expired ? 'var(--red)' : 'var(--ink)' }}>{remaining.label}</strong></>
                    )}
                  </div>
                </div>

                <button
                  type="button"
                  className="primary"
                  disabled={!canReview}
                  onClick={() => openReviewForm(right)}
                >
                  <i className="ti ti-star" /> Laisser un avis
                </button>
              </article>
            );
          })}
        </div>
      )}

      {selectedRight && (
        <div className="modal-backdrop" role="dialog" aria-modal="true" aria-labelledby="review-modal-title">
          <div className="modal">
            <div className="modal-head">
              <h2 id="review-modal-title">Déposer un avis</h2>
              <button
                type="button"
                className="ghost sm"
                onClick={() => setSelectedRight(null)}
                disabled={submitting}
                aria-label="Fermer le formulaire"
              >
                <i className="ti ti-x" />
              </button>
            </div>

            <form onSubmit={handleSubmitReview} className="stack">
              <div className="muted" style={{ fontSize: 13 }}>
                Évaluation de <strong>{formatUserName(selectedRight.revieweeId)}</strong>
              </div>

              <div className="form-group">
                <label>Note *</label>
                <StarRatingInput value={rating} onChange={setRating} disabled={submitting} />
              </div>

              <div className="form-group">
                <label htmlFor="review-comment">Commentaire (facultatif)</label>
                <textarea
                  id="review-comment"
                  className="textarea"
                  value={comment}
                  onChange={(e) => setComment(e.target.value)}
                  maxLength={500}
                  disabled={submitting}
                  placeholder="Ponctualité, conduite, ambiance du trajet…"
                />
                <span className="muted" style={{ textAlign: 'right' }}>{comment.length}/500</span>
              </div>

              {formError && (
                <div className="alert" role="alert" style={{ margin: 0 }}>
                  <i className="ti ti-alert-circle" />
                  <span>{formError}</span>
                </div>
              )}

              <div className="modal-actions">
                <button
                  type="button"
                  className="ghost"
                  onClick={() => setSelectedRight(null)}
                  disabled={submitting}
                >
                  Annuler
                </button>
                <button type="submit" className="primary" disabled={submitting}>
                  {submitting && <i className="ti ti-loader-2 spin" />}
                  Publier l'avis
                </button>
              </div>
            </form>
          </div>
        </div>
      )}
    </div>
  );
}

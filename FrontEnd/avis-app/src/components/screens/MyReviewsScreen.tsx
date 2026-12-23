import { useCallback, useEffect, useState, type FormEvent } from 'react';
import { ApiError } from '../../services/http';
import { reviewRightsService } from '../../services/reviewRightsService';
import { reviewsService } from '../../services/reviewsService';
import type { Review, ReviewRight } from '../../types/avis';
import { formatDateTime, formatRemainingTime, formatUserName } from '../../utils/format';
import { StatusBadge } from '../shared/Badges';
import ConfirmModal from '../shared/ConfirmModal';
import { StarDisplay, StarRatingInput } from '../shared/StarRating';

interface MyReviewsScreenProps {
  userId: string;
  notify: (text: string, tone?: 'green' | 'red' | 'amber') => void;
  onReviewsChanged: () => void;
}

export default function MyReviewsScreen({
  userId,
  notify,
  onReviewsChanged,
}: MyReviewsScreenProps) {
  const [rights, setRights] = useState<ReviewRight[]>([]);
  const [reviews, setReviews] = useState<Review[]>([]);
  const [loading, setLoading] = useState(false);
  const [error, setError] = useState<string | null>(null);

  // Formulaire de dépôt d'avis
  const [selectedRight, setSelectedRight] = useState<ReviewRight | null>(null);
  const [rating, setRating] = useState<number>(5);
  const [comment, setComment] = useState('');
  const [formError, setFormError] = useState<string | null>(null);
  const [submitting, setSubmitting] = useState(false);

  // Modification d'un avis publié
  const [editing, setEditing] = useState<Review | null>(null);
  const [editRating, setEditRating] = useState(5);
  const [editComment, setEditComment] = useState('');
  const [saving, setSaving] = useState(false);

  // Suppression d'un avis publié
  const [deleting, setDeleting] = useState<Review | null>(null);
  const [deletingBusy, setDeletingBusy] = useState(false);

  const loadAll = useCallback(async () => {
    const trimmed = userId.trim();
    if (!trimmed) return;
    setLoading(true);
    setError(null);
    try {
      const [rightsList, reviewsList] = await Promise.all([
        reviewRightsService.getByReviewer(trimmed),
        reviewsService.getByReviewer(trimmed),
      ]);
      rightsList.sort((a, b) => new Date(b.createdAt).getTime() - new Date(a.createdAt).getTime());
      reviewsList.sort((a, b) => new Date(b.createdAt).getTime() - new Date(a.createdAt).getTime());
      setRights(rightsList);
      setReviews(reviewsList);
    } catch (err) {
      setError(err instanceof Error ? err.message : 'Erreur lors du chargement de vos avis');
    } finally {
      setLoading(false);
    }
  }, [userId]);

  useEffect(() => {
    loadAll();
  }, [loadAll]);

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
      await loadAll();
      onReviewsChanged();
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

  const startEdit = (review: Review) => {
    setEditing(review);
    setEditRating(review.rating);
    setEditComment(review.comment ?? '');
  };

  const handleSaveEdit = async (e: FormEvent) => {
    e.preventDefault();
    if (!editing) return;
    setSaving(true);
    try {
      await reviewsService.update(editing.id, {
        rating: editRating,
        comment: editComment.trim() || undefined,
      });
      notify('Avis modifié avec succès.', 'green');
      setEditing(null);
      await loadAll();
      onReviewsChanged();
    } catch (err) {
      notify(err instanceof Error ? err.message : 'Impossible de modifier cet avis', 'red');
    } finally {
      setSaving(false);
    }
  };

  const handleConfirmDelete = async () => {
    if (!deleting) return;
    setDeletingBusy(true);
    try {
      await reviewsService.remove(deleting.id);
      notify('Avis supprimé et score recalculé.', 'green');
      setDeleting(null);
      await loadAll();
      onReviewsChanged();
    } catch (err) {
      notify(err instanceof Error ? err.message : 'Impossible de supprimer cet avis', 'red');
    } finally {
      setDeletingBusy(false);
    }
  };

  if (!userId.trim()) {
    return (
      <div className="empty">
        <i className="ti ti-user-question" />
        <h3>Utilisateur requis</h3>
        <p>Sélectionnez un utilisateur dans la barre supérieure pour consulter ses avis.</p>
      </div>
    );
  }

  return (
    <div className="stack">
      <div className="row-between">
        <div>
          <h2 className="section-title" style={{ marginTop: 0 }}>À évaluer ({rights.length})</h2>
          <p className="muted">Seuls les droits au statut « En attente » permettent de déposer un avis.</p>
        </div>
        <button type="button" className="ghost sm" onClick={loadAll} disabled={loading}>
          <i className={`ti ti-refresh ${loading ? 'spin' : ''}`} /> Actualiser
        </button>
      </div>

      {error && (
        <div className="alert" role="alert">
          <i className="ti ti-alert-circle" />
          <span>{error}</span>
        </div>
      )}

      {loading && rights.length === 0 && reviews.length === 0 ? (
        <div className="loading-box">
          <i className="ti ti-loader-2 spin" />
          <p>Chargement de vos droits et avis…</p>
        </div>
      ) : rights.length === 0 && !error ? (
        <div className="empty">
          <i className="ti ti-ticket-off" />
          <h3>Aucun droit d'avis pour cet utilisateur</h3>
          <p>Les droits d'avis sont générés à la fin d'un trajet ou d'une réservation terminée.</p>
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

      <h2 className="section-title">Mes avis publiés ({reviews.length})</h2>

      {reviews.length === 0 && !loading ? (
        <div className="empty">
          <i className="ti ti-message-off" />
          <h3>Aucun avis publié</h3>
          <p>Utilisez un droit d'avis en attente ci-dessus pour évaluer un trajet terminé.</p>
        </div>
      ) : (
        <div className="grid">
          {reviews.map((rev) => (
            <article key={rev.id} className="card stack">
              <div className="row-between">
                <StarDisplay value={rev.rating} />
                <span className="muted">{formatDateTime(rev.createdAt)}</span>
              </div>

              <div style={{ fontSize: 14 }}>
                <div className="muted">
                  Pour <strong>{formatUserName(rev.revieweeId)}</strong>
                </div>
                <p style={{ margin: '10px 0 0' }}>
                  {rev.comment ? rev.comment : <em className="muted">Aucun commentaire</em>}
                </p>
              </div>

              <div className="row-gap" style={{ marginTop: 'auto', paddingTop: 8 }}>
                <button type="button" className="ghost sm" onClick={() => startEdit(rev)}>
                  <i className="ti ti-edit" /> Modifier
                </button>
                <button type="button" className="danger sm" onClick={() => setDeleting(rev)}>
                  <i className="ti ti-trash" /> Supprimer
                </button>
              </div>
            </article>
          ))}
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

      {editing && (
        <div className="modal-backdrop" role="dialog" aria-modal="true" aria-labelledby="edit-review-title">
          <div className="modal">
            <div className="modal-head">
              <h2 id="edit-review-title">Modifier mon avis</h2>
              <button
                type="button"
                className="ghost sm"
                onClick={() => setEditing(null)}
                disabled={saving}
                aria-label="Fermer"
              >
                <i className="ti ti-x" />
              </button>
            </div>
            <form onSubmit={handleSaveEdit} className="stack">
              <div className="form-group">
                <label>Nouvelle note *</label>
                <StarRatingInput value={editRating} onChange={setEditRating} disabled={saving} />
              </div>
              <div className="form-group">
                <label htmlFor="edit-comment">Commentaire</label>
                <textarea
                  id="edit-comment"
                  className="textarea"
                  value={editComment}
                  onChange={(e) => setEditComment(e.target.value)}
                  maxLength={500}
                  disabled={saving}
                />
              </div>
              <div className="modal-actions">
                <button type="button" className="ghost" onClick={() => setEditing(null)} disabled={saving}>
                  Annuler
                </button>
                <button type="submit" className="primary" disabled={saving}>
                  {saving && <i className="ti ti-loader-2 spin" />}
                  Enregistrer
                </button>
              </div>
            </form>
          </div>
        </div>
      )}

      <ConfirmModal
        open={Boolean(deleting)}
        title="Supprimer cet avis ?"
        message="Cette action est définitive et recalculera automatiquement le score de confiance de l'utilisateur évalué."
        confirmLabel="Supprimer"
        busy={deletingBusy}
        onConfirm={handleConfirmDelete}
        onCancel={() => setDeleting(null)}
      />
    </div>
  );
}

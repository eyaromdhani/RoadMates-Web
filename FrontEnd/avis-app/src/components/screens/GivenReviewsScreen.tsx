import { useCallback, useEffect, useState, type FormEvent } from 'react';
import { reviewsService } from '../../services/reviewsService';
import type { Review } from '../../types/avis';
import { formatDateTime, formatUserName } from '../../utils/format';
import ConfirmModal from '../shared/ConfirmModal';
import { StarDisplay, StarRatingInput } from '../shared/StarRating';

interface GivenReviewsScreenProps {
  userId: string;
  notify: (text: string, tone?: 'green' | 'red' | 'amber') => void;
}

export default function GivenReviewsScreen({ userId, notify }: GivenReviewsScreenProps) {
  const [reviews, setReviews] = useState<Review[]>([]);
  const [loading, setLoading] = useState(false);
  const [error, setError] = useState<string | null>(null);

  const [editing, setEditing] = useState<Review | null>(null);
  const [editRating, setEditRating] = useState(5);
  const [editComment, setEditComment] = useState('');
  const [saving, setSaving] = useState(false);

  const [deleting, setDeleting] = useState<Review | null>(null);
  const [deletingBusy, setDeletingBusy] = useState(false);

  const loadReviews = useCallback(async () => {
    if (!userId.trim()) return;
    setLoading(true);
    setError(null);
    try {
      const list = await reviewsService.getByReviewer(userId.trim());
      list.sort((a, b) => new Date(b.createdAt).getTime() - new Date(a.createdAt).getTime());
      setReviews(list);
    } catch (err) {
      setError(err instanceof Error ? err.message : 'Erreur lors du chargement des avis donnés');
    } finally {
      setLoading(false);
    }
  }, [userId]);

  useEffect(() => {
    loadReviews();
  }, [loadReviews]);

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
      await loadReviews();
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
      await loadReviews();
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
        <h3>Identifiant utilisateur requis</h3>
        <p>Saisissez un identifiant utilisateur pour voir les avis qu'il a publiés.</p>
      </div>
    );
  }

  return (
    <div>
      <div className="row-between">
        <div>
          <h2 className="section-title" style={{ marginTop: 0 }}>Mes avis donnés</h2>
          <p className="muted">Vous pouvez modifier la note et le commentaire ou supprimer un avis.</p>
        </div>
        <button type="button" className="ghost sm" onClick={loadReviews} disabled={loading}>
          <i className={`ti ti-refresh ${loading ? 'spin' : ''}`} /> Actualiser
        </button>
      </div>

      {error && (
        <div className="alert" role="alert">
          <i className="ti ti-alert-circle" />
          <span>{error}</span>
        </div>
      )}

      {loading && reviews.length === 0 ? (
        <div className="loading-box">
          <i className="ti ti-loader-2 spin" />
          <p>Chargement de vos avis…</p>
        </div>
      ) : reviews.length === 0 && !error ? (
        <div className="empty">
          <i className="ti ti-message-off" />
          <h3>Aucun avis publié</h3>
          <p>Utilisez un droit d'avis en attente pour évaluer un trajet terminé.</p>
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

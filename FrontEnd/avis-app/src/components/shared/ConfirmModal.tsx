import { useEffect } from 'react';

interface ConfirmModalProps {
  open: boolean;
  title: string;
  message: string;
  confirmLabel?: string;
  busy?: boolean;
  onConfirm: () => void;
  onCancel: () => void;
}

export default function ConfirmModal({
  open,
  title,
  message,
  confirmLabel = 'Confirmer',
  busy = false,
  onConfirm,
  onCancel,
}: ConfirmModalProps) {
  useEffect(() => {
    if (!open) return;
    const onKey = (e: KeyboardEvent) => {
      if (e.key === 'Escape' && !busy) onCancel();
    };
    window.addEventListener('keydown', onKey);
    return () => window.removeEventListener('keydown', onKey);
  }, [open, busy, onCancel]);

  if (!open) return null;

  return (
    <div className="modal-backdrop" role="dialog" aria-modal="true" aria-labelledby="confirm-title">
      <div className="modal">
        <div className="modal-head">
          <h2 id="confirm-title">{title}</h2>
          <button type="button" className="ghost sm" onClick={onCancel} disabled={busy} aria-label="Fermer">
            <i className="ti ti-x" />
          </button>
        </div>
        <p className="muted" style={{ fontSize: 14, color: 'var(--ink)' }}>{message}</p>
        <div className="modal-actions">
          <button type="button" className="ghost" onClick={onCancel} disabled={busy}>
            Annuler
          </button>
          <button type="button" className="danger" onClick={onConfirm} disabled={busy}>
            {busy && <i className="ti ti-loader-2 spin" />}
            {confirmLabel}
          </button>
        </div>
      </div>
    </div>
  );
}

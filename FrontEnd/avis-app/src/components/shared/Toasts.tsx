export interface ToastItem {
  id: string;
  text: string;
  tone: 'green' | 'red' | 'amber';
}

export default function Toasts({ toasts }: { toasts: ToastItem[] }) {
  if (toasts.length === 0) return null;
  return (
    <div className="toasts" role="status" aria-live="polite">
      {toasts.map((t) => (
        <div key={t.id} className={`toast ${t.tone}`}>
          <i
            className={`ti ${
              t.tone === 'red'
                ? 'ti-alert-circle'
                : t.tone === 'amber'
                ? 'ti-alert-triangle'
                : 'ti-circle-check'
            }`}
          />
          <span>{t.text}</span>
        </div>
      ))}
    </div>
  );
}

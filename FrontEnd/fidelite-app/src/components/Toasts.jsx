const ICONS = { green: 'ti-circle-check', red: 'ti-alert-circle', violet: 'ti-list-numbers', amber: 'ti-alert-triangle' };

export default function Toasts({ toasts }) {
  return (
    <div className="toasts" role="status">
      {toasts.map((t) => (
        <div key={t.id} className={`toast ${t.tone}`}>
          <i className={`ti ${ICONS[t.tone] ?? 'ti-info-circle'}`} /> {t.text}
        </div>
      ))}
    </div>
  );
}

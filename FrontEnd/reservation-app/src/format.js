// Petites fonctions d'affichage partagées

export const STATUS = {
  EN_ATTENTE: { label: 'En attente de paiement', tone: 'amber', icon: 'ti-hourglass' },
  CONFIRMEE: { label: 'Confirmée', tone: 'green', icon: 'ti-circle-check' },
  LISTE_ATTENTE: { label: "Liste d'attente", tone: 'violet', icon: 'ti-list-numbers' },
  TERMINEE: { label: 'Terminée', tone: 'blue', icon: 'ti-flag-check' },
  ANNULEE: { label: 'Annulée', tone: 'red', icon: 'ti-circle-x' },
  EXPIREE: { label: 'Expirée', tone: 'gray', icon: 'ti-clock-off' },
};

export function dt(value) {
  if (!value) return '—';
  const d = new Date(value);
  return d.toLocaleString('fr-FR', {
    weekday: 'short', day: '2-digit', month: 'short', hour: '2-digit', minute: '2-digit',
  });
}

export function hour(value) {
  if (!value) return '—';
  return new Date(value).toLocaleTimeString('fr-FR', { hour: '2-digit', minute: '2-digit' });
}

export function money(value) {
  const n = Number(value ?? 0);
  return `${n.toLocaleString('fr-FR', { maximumFractionDigits: 2 })} DT`;
}

export function timeAgo(value) {
  const s = Math.round((Date.now() - new Date(value).getTime()) / 1000);
  if (s < 60) return "à l'instant";
  if (s < 3600) return `il y a ${Math.floor(s / 60)} min`;
  if (s < 86400) return `il y a ${Math.floor(s / 3600)} h`;
  return `il y a ${Math.floor(s / 86400)} j`;
}

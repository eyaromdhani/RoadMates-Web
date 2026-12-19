// Petites fonctions d'affichage partagées (mêmes helpers que le front Reservation)

export const RIDE_STATUS = {
  OPEN: { label: 'Ouvert', tone: 'green', icon: 'ti-circle-check' },
  FULL: { label: 'Complet', tone: 'violet', icon: 'ti-users' },
  STARTED: { label: 'En cours', tone: 'blue', icon: 'ti-player-play' },
  COMPLETED: { label: 'Terminé', tone: 'gray', icon: 'ti-flag-check' },
  CANCELLED: { label: 'Annulé', tone: 'red', icon: 'ti-circle-x' },
  SUSPENDED: { label: 'Suspendu', tone: 'amber', icon: 'ti-alert-triangle' },
};

export const ACTIVE = ['OPEN', 'FULL', 'STARTED', 'SUSPENDED'];

export function dt(value) {
  if (!value) return '—';
  const d = new Date(value);
  return d.toLocaleString('fr-FR', {
    weekday: 'short', day: '2-digit', month: 'short', hour: '2-digit', minute: '2-digit',
  });
}

export function money(value) {
  const n = Number(value ?? 0);
  return `${n.toLocaleString('fr-FR', { maximumFractionDigits: 2 })} DT`;
}

const pad = (n) => String(n).padStart(2, '0');

/** Date -> valeur d'un <input type="datetime-local"> (heure locale) */
export function localInput(d) {
  return `${d.getFullYear()}-${pad(d.getMonth() + 1)}-${pad(d.getDate())}T${pad(d.getHours())}:${pad(d.getMinutes())}`;
}

/** "2027-01-20T10:00:00" -> "2027-01-20T10:00" */
export function toLocalInput(value) {
  return value ? String(value).slice(0, 16) : '';
}

/** "2027-01-20T10:00" -> "2027-01-20T10:00:00" (format attendu par Trajets) */
export function toApiDate(value) {
  return value && value.length === 16 ? `${value}:00` : value;
}

/** Prévisualisation de la politique d'annulation (la décision finale est prise par Trajets). */
export function cancelPreview(departure) {
  const hours = (new Date(departure).getTime() - Date.now()) / 3600000;
  if (hours >= 24) {
    return { tone: 'green', text: 'Plus de 24 h avant le départ : annulation sans pénalité.' };
  }
  if (hours >= 2) {
    return { tone: 'amber', text: 'Entre 2 h et 24 h avant le départ : pénalité de 10 points + 5 par passager confirmé (max 50).' };
  }
  return { tone: 'red', text: 'Moins de 2 h avant le départ : pénalité de 30 points + 10 par passager confirmé (max 100).' };
}

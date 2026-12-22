// Petites fonctions d'affichage partagées (mêmes helpers que les fronts Reservation et Trajets)

export const LEVELS = {
  BRONZE: { label: 'Bronze', tone: 'amber', icon: 'ti-medal', min: 0, next: 100, nextLabel: 'Argent' },
  SILVER: { label: 'Argent', tone: 'blue', icon: 'ti-medal-2', min: 100, next: 300, nextLabel: 'Or' },
  GOLD: { label: 'Or', tone: 'violet', icon: 'ti-trophy', min: 300, next: null, nextLabel: null },
};

export const TX_TYPES = {
  RIDE_COMPLETED: { label: 'Trajet terminé', icon: 'ti-flag-check', tone: 'green' },
  REVIEW_SUBMITTED: { label: 'Avis publié', icon: 'ti-star', tone: 'blue' },
  REDEMPTION: { label: 'Échange de points', icon: 'ti-gift', tone: 'violet' },
};

export const CONDITIONS = {
  RIDES_COMPLETED: { label: 'Trajets terminés', unit: 'trajet(s) terminé(s)' },
  REVIEWS_SUBMITTED: { label: 'Avis publiés', unit: 'avis publié(s)' },
  POINTS_REACHED: { label: 'Points cumulés', unit: 'point(s)' },
};

export const RIDE_STATUS = {
  OPEN: { label: 'Ouvert', tone: 'green' },
  FULL: { label: 'Complet', tone: 'violet' },
  STARTED: { label: 'En cours', tone: 'blue' },
  COMPLETED: { label: 'Terminé', tone: 'gray' },
  CANCELLED: { label: 'Annulé', tone: 'red' },
  SUSPENDED: { label: 'Suspendu', tone: 'amber' },
};

export const OUTCOMES = {
  AWARDED: { label: 'Points crédités', tone: 'green' },
  ALREADY_SETTLED: { label: 'Déjà réglé', tone: 'gray' },
  SKIPPED: { label: 'Ignoré', tone: 'amber' },
};

// Miroir (indicatif) des règles de application.properties : la décision finale est prise par Fidélité.
export const RULES = {
  redeemCapDt: 100,
  redeemCapDays: 30,
  trustMinReviews: 3,
  tier1: { rating: 4.5, percent: 20 },
  tier2: { rating: 4.0, percent: 10 },
  driverBonusPerPassenger: 2,
  driverBonusMaxPassengers: 4,
  pointsPerRide: 10,
  pointsPerReview: 5,
};

export function trustBonusPercent(trust) {
  if (!trust || trust.reviewCount == null || trust.averageRating == null) return 0;
  if (trust.reviewCount < RULES.trustMinReviews) return 0;
  if (trust.averageRating >= RULES.tier1.rating) return RULES.tier1.percent;
  if (trust.averageRating >= RULES.tier2.rating) return RULES.tier2.percent;
  return 0;
}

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

export function pts(value) {
  const n = Number(value ?? 0);
  return `${n > 0 ? '+' : ''}${n.toLocaleString('fr-FR')} pts`;
}

export function timeAgo(value) {
  const s = Math.round((Date.now() - new Date(value).getTime()) / 1000);
  if (s < 60) return "à l'instant";
  if (s < 3600) return `il y a ${Math.floor(s / 60)} min`;
  if (s < 86400) return `il y a ${Math.floor(s / 3600)} h`;
  return `il y a ${Math.floor(s / 86400)} j`;
}

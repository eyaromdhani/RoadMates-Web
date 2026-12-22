// Comme les sélecteurs « Passager » (Reservation) et « Conducteur » (Trajets) :
// le sélecteur remplace la connexion pour la démo. Les identifiants sont les mêmes que dans les deux autres fronts,
// car Fidélité reçoit ces userId via BookingConfirmed (passagers) et via Trajets (conducteurs).
export const PASSENGERS = ['1', '2', '3', '4', '5'].map((id) => ({ id, name: `Passager ${id}` }));

export const DRIVERS = [1, 2, 3, 4].map((n) => ({
  id: String(n).repeat(8) + '-' + String(n).repeat(4) + '-' + String(n).repeat(4) + '-' + String(n).repeat(4) + '-' + String(n).repeat(12),
  name: `Conducteur ${n}`,
}));

export const PEOPLE = [...PASSENGERS, ...DRIVERS];

export function nameOf(id) {
  return PEOPLE.find((p) => p.id === id)?.name ?? (id ? `${String(id).slice(0, 8)}…` : '—');
}

import type { RightStatus, TrustLevel } from '../types/avis';

export function formatDateTime(iso: string | null | undefined): string {
  if (!iso) return '—';
  const d = new Date(iso);
  if (Number.isNaN(d.getTime())) return iso;
  return d.toLocaleString('fr-FR', {
    day: '2-digit',
    month: 'short',
    year: 'numeric',
    hour: '2-digit',
    minute: '2-digit',
  });
}

export function formatRemainingTime(expiresAt: string | null | undefined): {
  label: string;
  expired: boolean;
} {
  if (!expiresAt) return { label: 'Sans expiration', expired: false };
  const target = new Date(expiresAt).getTime();
  if (Number.isNaN(target)) return { label: 'Date invalide', expired: false };

  const diffMs = target - Date.now();
  if (diffMs <= 0) {
    return { label: 'Expiré', expired: true };
  }

  const totalMinutes = Math.floor(diffMs / 60000);
  const days = Math.floor(totalMinutes / (60 * 24));
  const hours = Math.floor((totalMinutes % (60 * 24)) / 60);
  const minutes = totalMinutes % 60;

  if (days > 0) {
    return { label: `${days} j ${hours} h restant${days > 1 ? 's' : ''}`, expired: false };
  }
  if (hours > 0) {
    return { label: `${hours} h ${minutes} min restantes`, expired: false };
  }
  return { label: `${Math.max(1, minutes)} min restante${minutes > 1 ? 's' : ''}`, expired: false };
}

export function formatPercent(value: number | null | undefined): string {
  if (value === null || value === undefined || Number.isNaN(value)) return '0 %';
  const normalized = value <= 1 && value >= 0 ? value * 100 : value;
  return `${Math.round(normalized)} %`;
}

export interface UserProfile {
  id: string;
  fullName: string;
  role: 'Passager' | 'Conducteur';
}

export const USER_PROFILES: UserProfile[] = [
  { id: '1', fullName: 'Youssef Ben Ali', role: 'Passager' },
  { id: '2', fullName: 'Sarra Mansouri', role: 'Passager' },
  { id: '3', fullName: 'Mehdi Trabelsi', role: 'Passager' },
  { id: '4', fullName: 'Ines Gharbi', role: 'Passager' },
  { id: '5', fullName: 'Amine Jaziri', role: 'Passager' },
  { id: '11111111-1111-1111-1111-111111111111', fullName: 'Karim Bouazizi', role: 'Conducteur' },
  { id: '22222222-2222-2222-2222-222222222222', fullName: 'Nour Haddad', role: 'Conducteur' },
  { id: '33333333-3333-3333-3333-333333333333', fullName: 'Sami Khelifi', role: 'Conducteur' },
  { id: '44444444-4444-4444-4444-444444444444', fullName: 'Rim Ayari', role: 'Conducteur' },
];

const USER_MAP = new Map<string, UserProfile>(USER_PROFILES.map((u) => [u.id, u]));

export function getUserProfile(userId: string | null | undefined): {
  fullName: string;
  role: 'Passager' | 'Conducteur' | null;
} {
  if (!userId) return { fullName: 'Utilisateur', role: null };
  const found = USER_MAP.get(userId);
  if (found) return { fullName: found.fullName, role: found.role };
  if (/^\d+$/.test(userId)) return { fullName: `Membre #${userId}`, role: null };
  return { fullName: `Membre ${userId.slice(0, 6)}`, role: null };
}

export function formatUserName(userId: string | null | undefined): string {
  const { fullName, role } = getUserProfile(userId);
  return role ? `${fullName} (${role})` : fullName;
}

export const RIGHT_STATUS_META: Record<
  RightStatus,
  { label: string; tone: 'amber' | 'green' | 'gray' | 'red'; icon: string }
> = {
  PENDING: { label: 'En attente', tone: 'amber', icon: 'ti-clock' },
  USED: { label: 'Utilisé', tone: 'green', icon: 'ti-circle-check' },
  EXPIRED: { label: 'Expiré', tone: 'gray', icon: 'ti-clock-off' },
  CANCELLED: { label: 'Annulé', tone: 'red', icon: 'ti-circle-x' },
};

export const TRUST_LEVEL_META: Record<
  TrustLevel,
  { label: string; tone: 'blue' | 'green' | 'amber' | 'red'; icon: string }
> = {
  NOUVEAU: { label: 'Nouveau', tone: 'blue', icon: 'ti-sparkles' },
  FIABLE: { label: 'Fiable', tone: 'green', icon: 'ti-shield-check' },
  MOYEN: { label: 'Moyen', tone: 'amber', icon: 'ti-shield-half' },
  A_SURVEILLER: { label: 'À surveiller', tone: 'red', icon: 'ti-alert-triangle' },
};

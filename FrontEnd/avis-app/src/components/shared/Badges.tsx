import type { RightStatus, TrustLevel } from '../../types/avis';
import { RIGHT_STATUS_META, TRUST_LEVEL_META } from '../../utils/format';

export function TrustBadge({ level }: { level: TrustLevel }) {
  const meta = TRUST_LEVEL_META[level] ?? TRUST_LEVEL_META.NOUVEAU;
  return (
    <span className={`badge ${meta.tone}`}>
      <i className={`ti ${meta.icon}`} />
      {meta.label}
    </span>
  );
}

export function StatusBadge({ status }: { status: RightStatus }) {
  const meta = RIGHT_STATUS_META[status] ?? RIGHT_STATUS_META.PENDING;
  return (
    <span className={`badge ${meta.tone}`}>
      <i className={`ti ${meta.icon}`} />
      {meta.label}
    </span>
  );
}

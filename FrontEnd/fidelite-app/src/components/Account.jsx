import { useState } from 'react';
import { api } from '../api.js';
import { CONDITIONS, LEVELS, RULES, TX_TYPES, dt, money, pts, trustBonusPercent } from '../format.js';

export default function Account({ userId, account, error, history, earned, allBadges, trust, notify, reload, goRewards }) {
  const [busy, setBusy] = useState(false);

  async function create() {
    setBusy(true);
    try {
      await api.createAccount(userId);
      notify('Compte fidélité créé', 'green');
      await reload();
    } catch (e) {
      notify(e.message, 'red');
    } finally {
      setBusy(false);
    }
  }

  if (error) {
    return <div className="alert"><i className="ti ti-plug-connected-x" /> {error} — le Gateway et Fidélité sont-ils démarrés ?</div>;
  }
  if (account === undefined) {
    return <div className="empty"><i className="ti ti-loader-2 spin" /><h3>Chargement…</h3></div>;
  }
  if (account === null) {
    return (
        <div className="empty">
          <i className="ti ti-award-off" />
          <h3>Pas encore de compte fidélité</h3>
          <p>Il se crée tout seul au premier trajet terminé ou au premier avis. Vous pouvez aussi l’ouvrir maintenant.</p>
          <button className="primary" onClick={create} disabled={busy}>
            {busy ? <i className="ti ti-loader-2 spin" /> : <i className="ti ti-plus" />} Créer mon compte fidélité
          </button>
        </div>
    );
  }

  const lvl = LEVELS[account.level] ?? LEVELS.BRONZE;
  const points = account.pointsBalance ?? 0;
  // Le niveau et les badges de points reposent sur les points gagnés depuis toujours (pas sur le solde) :
  // échanger des points ne fait donc jamais redescendre de niveau.
  const lifetime = history.filter((h) => h.points > 0).reduce((s, h) => s + h.points, 0);
  const pct = lvl.next ? Math.min(100, Math.max(0, Math.round(((lifetime - lvl.min) / (lvl.next - lvl.min)) * 100))) : 100;

  const count = (type) => history.filter((h) => h.type === type).length;
  const rides = count('RIDE_COMPLETED');
  const reviews = count('REVIEW_SUBMITTED');
  const spent = history.filter((h) => h.type === 'REDEMPTION').reduce((s, h) => s - h.points, 0);

  const progressOf = (b) => ({
    RIDES_COMPLETED: rides,
    REVIEWS_SUBMITTED: reviews,
    POINTS_REACHED: lifetime,
  }[b.conditionType] ?? 0);
  const earnedIds = new Map(earned.map((e) => [e.badge?.id, e.awardedAt]));

  const bonus = trustBonusPercent(trust);
  const hasRating = trust && trust.reviewCount > 0;

  return (
      <>
        <div className="loyalty-card">
          <div className="loyalty-main">
            <small>Points disponibles</small>
            <b>{points.toLocaleString('fr-FR')}</b>
            <span className="loyalty-level"><i className={`ti ${lvl.icon}`} /> Niveau {lvl.label}</span>
          </div>
          <div className="loyalty-progress">
            <div className="bar light"><div style={{ width: `${pct}%` }} /></div>
            <p>
              {lvl.next
                  ? `Encore ${Math.max(lvl.next - lifetime, 0)} point${lvl.next - lifetime > 1 ? 's' : ''} gagné${lvl.next - lifetime > 1 ? 's' : ''} pour atteindre le niveau ${lvl.nextLabel}. Échanger des points ne vous fait pas redescendre.`
                  : 'Vous avez atteint le niveau maximum. Bravo !'}
            </p>
          </div>
          <button className="ghost" onClick={goRewards}><i className="ti ti-gift" /> Échanger mes points</button>
        </div>

        <div className="stats spaced">
          <Stat icon="ti-flag-check" label="Trajets récompensés" value={rides} />
          <Stat icon="ti-star" label="Avis récompensés" value={reviews} />
          <Stat icon="ti-gift" label="Points échangés" value={spent} />
          <Stat icon="ti-thumb-up" label="Ma note" value={hasRating ? `${Number(trust.averageRating).toFixed(1)} / 5` : '—'} />
        </div>

        <div className={`info ${bonus > 0 ? 'green' : 'gray'} spaced`}>
          <i className="ti ti-sparkles" />
          {bonus > 0
              ? `Bonus de réputation actif : +${bonus} % de points à chaque trajet réglé.`
              : hasRating && trust.reviewCount < RULES.trustMinReviews
                  ? `Bonus de réputation : encore ${RULES.trustMinReviews - trust.reviewCount} avis à recevoir pour le débloquer (note de ${RULES.tier2.rating} ou plus).`
                  : `Bonus de réputation : +${RULES.tier2.percent} % dès ${RULES.tier2.rating} de moyenne, +${RULES.tier1.percent} % dès ${RULES.tier1.rating}, avec au moins ${RULES.trustMinReviews} avis.`}
        </div>

        <h2 className="section">Badges</h2>
        {allBadges.length === 0 ? (
            <p className="muted">Aucun badge dans le catalogue pour l’instant. Ajoutez-en dans l’onglet Administration.</p>
        ) : (
            <div className="badges-grid">
              {allBadges.map((b) => {
                const got = earnedIds.has(b.id);
                const value = progressOf(b);
                return (
                    <div key={b.id} className={`badge-card ${got ? 'got' : 'locked'}`}>
                      <span className="badge-icon"><i className={`ti ${got ? 'ti-rosette-discount-check' : 'ti-lock'}`} /></span>
                      <div>
                        <b>{b.name}</b>
                        <p>{b.description}</p>
                        {got ? (
                            <small>Obtenu le {dt(earnedIds.get(b.id))}</small>
                        ) : (
                            <small>{Math.min(value, b.threshold)} / {b.threshold} {CONDITIONS[b.conditionType]?.unit ?? ''}</small>
                        )}
                      </div>
                    </div>
                );
              })}
            </div>
        )}

        <h2 className="section">Historique</h2>
        {history.length === 0 ? (
            <p className="muted">Aucune opération pour l’instant. Les points arrivent après un trajet terminé ou un avis publié.</p>
        ) : (
            <ul className="tx-list">
              {history.map((h) => {
                const t = TX_TYPES[h.type] ?? { label: h.type, icon: 'ti-circle', tone: 'gray' };
                return (
                    <li key={h.id}>
                      <span className={`tx-icon ${t.tone}`}><i className={`ti ${t.icon}`} /></span>
                      <div className="tx-text">
                        <b>{h.type === 'REDEMPTION' && h.reward ? `${t.label} · ${h.reward.name}` : t.label}</b>
                        <small>
                          {dt(h.createdAt)}
                          {h.rideId ? ` · trajet ${String(h.rideId).slice(0, 8)}…` : ''}
                          {h.creditAmountDT != null ? ` · crédit ${money(h.creditAmountDT)}` : ''}
                        </small>
                      </div>
                      <b className={`tx-points ${h.points < 0 ? 'neg' : 'pos'}`}>{pts(h.points)}</b>
                    </li>
                );
              })}
            </ul>
        )}
      </>
  );
}

function Stat({ icon, label, value }) {
  return (
      <div className="stat">
        <i className={`ti ${icon}`} />
        <div><small>{label}</small><b>{value}</b></div>
      </div>
  );
}
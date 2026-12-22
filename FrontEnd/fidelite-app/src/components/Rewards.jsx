import { useState } from 'react';
import { api } from '../api.js';
import { RULES, money } from '../format.js';

export default function Rewards({ userId, account, history, rewards, error, notify, reload }) {
  const [confirming, setConfirming] = useState(null); // id de la récompense en cours de confirmation
  const [busy, setBusy] = useState(false);

  const active = rewards.filter((r) => r.active).sort((a, b) => a.pointsCost - b.pointsCost);
  const points = account?.pointsBalance ?? 0;

  // Plafond de crédit sur la période glissante (indicatif : Fidélité refuse si dépassé)
  const since = Date.now() - RULES.redeemCapDays * 86400000;
  const used = history
      .filter((h) => h.type === 'REDEMPTION' && new Date(h.createdAt).getTime() >= since)
      .reduce((s, h) => s + Number(h.creditAmountDT ?? 0), 0);
  const capPct = Math.min(100, Math.round((used / RULES.redeemCapDt) * 100));

  async function redeem(reward) {
    setBusy(true);
    try {
      await api.redeem(userId, reward.id);
      notify(`Échange confirmé · ${money(reward.creditAmountDT)} crédités sur votre portefeuille`, 'green');
      setConfirming(null);
      await reload();
    } catch (e) {
      // 409 solde / plafond / portefeuille absent, 503 Paiement indisponible : messages de Fidélité affichés tels quels
      notify(e.message, 'red');
    } finally {
      setBusy(false);
    }
  }

  if (error) {
    return <div className="alert"><i className="ti ti-plug-connected-x" /> {error} — le Gateway et Fidélité sont-ils démarrés ?</div>;
  }

  return (
      <>
        <div className="stats">
          <div className="stat">
            <i className="ti ti-coins" />
            <div><small>Mes points</small><b>{account === undefined ? '…' : points.toLocaleString('fr-FR')}</b></div>
          </div>
          <div className="stat amber">
            <i className="ti ti-gauge" />
            <div>
              <small>Plafond sur {RULES.redeemCapDays} jours</small>
              <b>{money(used)} / {money(RULES.redeemCapDt)}</b>
              <div className="bar slim"><div style={{ width: `${capPct}%` }} /></div>
            </div>
          </div>
        </div>

        {account === null && (
            <div className="info gray spaced">
              <i className="ti ti-info-circle" />
              Vous n’avez pas encore de compte fidélité : il se crée au premier trajet terminé (onglet Mon compte pour l’ouvrir tout de suite).
            </div>
        )}

        {active.length === 0 && (
            <div className="empty">
              <i className="ti ti-gift-off" />
              <h3>Aucune récompense disponible</h3>
              <p>Le catalogue est vide. Ajoutez des récompenses dans l’onglet Administration.</p>
            </div>
        )}

        <div className="grid">
          {active.map((r, i) => {
            const missing = r.pointsCost - points;
            const can = account && missing <= 0;
            return (
                <article key={r.id} className={`ride reward ${can ? '' : 'dim'}`} style={{ animationDelay: `${i * 60}ms` }}>
                  <div className="ride-top">
                    <div>
                      <h3 className="reward-name">{r.name}</h3>
                      <span className="badge violet"><i className="ti ti-coins" /> {r.pointsCost} pts</span>
                    </div>
                    <div className="price">
                      {money(r.creditAmountDT)}
                      <small>de crédit</small>
                    </div>
                  </div>

                  {confirming === r.id ? (
                      <div className="confirm-box neutral">
                        <p>Échanger {r.pointsCost} points contre {money(r.creditAmountDT)} ? Les points ne sont débités que si le portefeuille peut recevoir le crédit.</p>
                        <div className="row">
                          <button className="ghost mini" onClick={() => setConfirming(null)} disabled={busy}>Annuler</button>
                          <button className="primary mini" onClick={() => redeem(r)} disabled={busy}>
                            {busy ? <i className="ti ti-loader-2 spin" /> : <i className="ti ti-check" />} Confirmer l’échange
                          </button>
                        </div>
                      </div>
                  ) : (
                      <div className="ride-actions reward-foot">
                  <span className="muted">
                    {account === undefined ? '' : can ? 'Vous avez assez de points' : `Il vous manque ${Math.max(missing, 0) || r.pointsCost} pts`}
                  </span>
                        <button className="primary" disabled={!can} onClick={() => setConfirming(r.id)}>
                          <i className="ti ti-gift" /> Échanger
                        </button>
                      </div>
                  )}
                </article>
            );
          })}
        </div>
      </>
  );
}
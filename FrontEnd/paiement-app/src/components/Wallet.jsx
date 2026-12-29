import { useState } from 'react';
import { api } from '../api.js';
import { money } from '../format.js';

const QUICK = [20, 50, 100];

export default function Wallet({ userId, wallet, unavailable, onChange, refresh }) {
  const [amount, setAmount] = useState('');
  const [error, setError] = useState('');
  const [success, setSuccess] = useState('');
  const [busy, setBusy] = useState(false);

  function changeAmount(value) {
    setAmount(value);
    setError('');
    setSuccess('');
  }

  async function submit(event) {
    event.preventDefault();
    if (busy) return;
    const creating = wallet === null;
    const value = Number(amount.trim().replace(',', '.'));
    if (!creating) {
      if (!Number.isFinite(value) || value <= 0) return setError('Entrez un montant supérieur à 0.');
      if (value > 10000) return setError('10 000 DT maximum par rechargement.');
      if (!/^\d+([.,]\d{1,2})?$/.test(amount.trim())) return setError('Utilisez deux décimales au maximum.');
    }

    setBusy(true);
    setError('');
    setSuccess('');
    try {
      const next = creating ? await api.createWallet(userId) : await api.deposit(userId, value);
      onChange(next);
      setAmount('');
      setSuccess(creating ? 'Portefeuille créé.' : `Portefeuille rechargé de ${money(value)}.`);
    } catch (e) {
      setError(e.message);
    } finally {
      setBusy(false);
    }
  }

  if (unavailable) {
    return (
      <div className="wallet-body alert" role="alert">
        Portefeuille indisponible.
        <button className="link" onClick={refresh}>Réessayer</button>
      </div>
    );
  }
  if (wallet === undefined) {
    return <div className="wallet-body" role="status">Chargement du portefeuille…</div>;
  }

  return (
    <form className={wallet ? 'wallet-body wallet-details' : 'wallet-body'} onSubmit={submit}>
      {wallet === null ? (
        <>
          <p>Créez votre portefeuille pour payer vos réservations.</p>
          <button className="primary" disabled={busy}>
            <i className="ti ti-plus" aria-hidden="true" /> Créer mon portefeuille
          </button>
        </>
      ) : (
        <>
          <div className="balance">
            <small>Solde disponible</small>
            <b>{money(wallet.balance)}</b>
            <span><i className="ti ti-user" aria-hidden="true" /> Passager {userId}</span>
          </div>
          <h2>Recharger mon portefeuille</h2>
          <div className="quick">
            {QUICK.map((q) => (
              <button type="button" key={q} disabled={busy} aria-pressed={amount === String(q)}
                onClick={() => changeAmount(String(q))}>
                +{q} DT
              </button>
            ))}
          </div>
          <div className="custom">
            <input
              inputMode="decimal" aria-label="Montant en DT" placeholder="Montant en DT"
              value={amount} onChange={(e) => changeAmount(e.target.value)} disabled={busy}
            />
            <button className="primary" type="submit" disabled={busy}>
              <i className="ti ti-arrow-up" aria-hidden="true" /> {busy ? 'En cours…' : 'Recharger'}
            </button>
          </div>
        </>
      )}
      {error && <p role="alert" className="field-error">{error}</p>}
      {success && <p role="status" className="success">{success}</p>}
    </form>
  );
}

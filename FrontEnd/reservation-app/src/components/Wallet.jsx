import { useCallback, useEffect, useRef, useState } from 'react';
import { api } from '../api.js';
import { money } from '../format.js';

const QUICK = [20, 50, 100];

// Solde du portefeuille (Paiement) + rechargement rapide
export default function Wallet({ userId, refreshKey, notify }) {
  const [wallet, setWallet] = useState(undefined); // undefined = chargement, null = pas de portefeuille
  const [open, setOpen] = useState(false);
  const [amount, setAmount] = useState('');
  const [error, setError] = useState(null);
  const [busy, setBusy] = useState(false);
  const [bump, setBump] = useState(false);
  const box = useRef(null);

  const load = useCallback(async () => {
    try {
      setWallet(await api.wallet(userId));
    } catch (e) {
      setWallet(/not found|introuvable|404/i.test(e.message) ? null : undefined);
    }
  }, [userId]);

  // Changement de passager : on repart de zéro. Puis relecture régulière, car le conducteur ou un événement
  // asynchrone (remboursement, annulation) peut modifier le solde à tout moment.
  useEffect(() => {
    setWallet(undefined);
    load();
    const t = setInterval(load, 8000);
    return () => clearInterval(t);
  }, [load]);

  // Une réservation a changé : lecture immédiate, puis une seconde fois le temps que Paiement traite l'événement
  useEffect(() => {
    load();
    const t = setTimeout(load, 1500);
    return () => clearTimeout(t);
  }, [load, refreshKey]);

  useEffect(() => {
    const close = (e) => { if (box.current && !box.current.contains(e.target)) setOpen(false); };
    document.addEventListener('mousedown', close);
    return () => document.removeEventListener('mousedown', close);
  }, []);

  async function create() {
    setBusy(true);
    try {
      setWallet(await api.createWallet(userId));
      notify('Portefeuille créé', 'green');
    } catch (e) {
      notify(e.message, 'red');
    } finally {
      setBusy(false);
    }
  }

  async function deposit(value) {
    const n = Number(String(value).replace(',', '.'));
    if (!n || n <= 0) { setError('Entrez un montant supérieur à 0'); return; }
    if (n > 10000) { setError('10 000 DT maximum par rechargement'); return; }
    setBusy(true);
    try {
      const w = await api.deposit(userId, Math.round(n * 100) / 100);
      setWallet(w);
      setAmount('');
      setOpen(false);
      setBump(true); setTimeout(() => setBump(false), 700);
      notify(`Portefeuille rechargé de ${money(n)}`, 'green');
    } catch (e) {
      setError(e.message);
    } finally {
      setBusy(false);
    }
  }

  return (
    <div className="wallet" ref={box}>
      <button className={`wallet-btn ${bump ? 'bump' : ''}`} onClick={() => setOpen((o) => !o)} aria-label="Portefeuille">
        <i className="ti ti-wallet" />
        {wallet === undefined ? '…' : wallet === null ? 'Aucun' : money(wallet.balance)}
      </button>

      {open && (
        <div className="panel wallet-panel">
          <div className="panel-head">
            <b>Mon portefeuille</b>
            <span>Passager {userId}</span>
          </div>

          {wallet === null ? (
            <div className="wallet-body">
              <p>Vous n’avez pas encore de portefeuille : il est nécessaire pour payer vos réservations.</p>
              <button className="primary full" onClick={create} disabled={busy}>
                <i className="ti ti-plus" /> Créer mon portefeuille
              </button>
            </div>
          ) : wallet === undefined ? (
            <div className="wallet-body"><p>Paiement est injoignable pour le moment.</p></div>
          ) : (
            <div className="wallet-body">
              <div className="balance">
                <small>Solde disponible</small>
                <b>{money(wallet.balance)}</b>
              </div>
              <div className="quick">
                {QUICK.map((q) => (
                  <button key={q} className="ghost" onClick={() => deposit(q)} disabled={busy}>+{q} DT</button>
                ))}
              </div>
              <form className="custom" onSubmit={(e) => { e.preventDefault(); deposit(amount); }}>
                <input
                  inputMode="decimal" placeholder="Autre montant"
                  value={amount} onChange={(e) => { setAmount(e.target.value); setError(null); }}
                />
                <button className="primary" disabled={busy}>
                  {busy ? <i className="ti ti-loader-2 spin" /> : <i className="ti ti-arrow-up" />} Recharger
                </button>
              </form>
              {error && <p className="field-error">{error}</p>}
            </div>
          )}
        </div>
      )}
    </div>
  );
}

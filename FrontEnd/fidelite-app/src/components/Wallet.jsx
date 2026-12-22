import { useCallback, useEffect, useRef, useState } from 'react';
import { api } from '../api.js';
import { money } from '../format.js';
import { nameOf } from '../people.js';

// Solde du portefeuille (Paiement) : c'est lui qui reçoit le crédit quand on échange des points.
export default function Wallet({ userId, refreshKey, notify }) {
  const [wallet, setWallet] = useState(undefined); // undefined = chargement / indisponible, null = pas de portefeuille
  const [open, setOpen] = useState(false);
  const [busy, setBusy] = useState(false);
  const [bump, setBump] = useState(false);
  const box = useRef(null);
  const last = useRef(null);

  const load = useCallback(async () => {
    try {
      const w = await api.wallet(userId);
      if (last.current !== null && Number(w.balance) !== last.current) {
        setBump(true); setTimeout(() => setBump(false), 700);
      }
      last.current = Number(w.balance);
      setWallet(w);
    } catch (e) {
      setWallet(/not found|introuvable|404/i.test(e.message) ? null : undefined);
    }
  }, [userId]);

  useEffect(() => { last.current = null; setWallet(undefined); load(); }, [load, refreshKey]);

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
                <span>{nameOf(userId)}</span>
              </div>
              {wallet === null ? (
                  <div className="wallet-body">
                    <p>Vous n’avez pas encore de portefeuille. Il est nécessaire pour recevoir le crédit de vos récompenses.</p>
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
                    <p>Le crédit de vos échanges de points est versé ici.</p>
                  </div>
              )}
            </div>
        )}
      </div>
  );
}
import { useState } from 'react';
import PaymentTab from './components/PaymentTab.jsx';

const PASSENGERS = [1, 2, 3, 4, 5];

export default function App() {
  const [userId, setUserId] = useState(1);
  const [revision, setRevision] = useState(0);
  const refresh = () => setRevision((n) => n + 1);

  return (
    <>
      <header className="topbar">
        <div className="brand">
          <span className="logo"><i className="ti ti-car" aria-hidden="true" /></span>
          <span>Road<b>Mates</b></span>
        </div>
        <span className="module"><i className="ti ti-wallet" aria-hidden="true" /> Paiement</span>
        <label className="who">
          <i className="ti ti-user" aria-hidden="true" />
          <select aria-label="Passager" value={userId} onChange={(e) => setUserId(Number(e.target.value))}>
            {PASSENGERS.map((id) => <option key={id} value={id}>Passager {id}</option>)}
          </select>
        </label>
        <button className="refresh" onClick={refresh} aria-label="Actualiser le portefeuille" title="Actualiser">
          <i className="ti ti-refresh" aria-hidden="true" />
        </button>
      </header>

      <section className="hero">
        <h1>Mon portefeuille</h1>
        <p>Rechargez votre solde et suivez les paiements et remboursements de vos trajets.</p>
      </section>
      <main>
        <PaymentTab key={userId} userId={userId} refreshKey={revision} refresh={refresh} />
      </main>
    </>
  );
}

import { useCallback, useEffect, useState } from 'react';
import { api } from './api.js';
import MyRides from './components/MyRides.jsx';
import PublishRide from './components/PublishRide.jsx';
import Vehicles from './components/Vehicles.jsx';
import Toasts from './components/Toasts.jsx';
import { ACTIVE } from './format.js';

// Comme le sélecteur « Passager » du front Reservation : le sélecteur remplace la connexion pour la démo.
const DRIVERS = [
  { id: '11111111-1111-1111-1111-111111111111', name: 'Conducteur 1' },
  { id: '22222222-2222-2222-2222-222222222222', name: 'Conducteur 2' },
  { id: '33333333-3333-3333-3333-333333333333', name: 'Conducteur 3' },
  { id: '44444444-4444-4444-4444-444444444444', name: 'Conducteur 4' },
];

const HERO = {
  rides: ['Vos trajets', 'Suivez vos trajets : modifiez, démarrez, terminez ou annulez en un clic.'],
  publish: ['Publier un trajet', 'Proposez vos places. Votre note et vos incidents sont vérifiés avant la publication.'],
  vehicles: ['Vos véhicules', 'Ajoutez les véhicules que vous utilisez pour vos trajets.'],
};

export default function App() {
  const [tab, setTab] = useState('rides');
  const [driverId, setDriverId] = useState(DRIVERS[0].id);
  const [rides, setRides] = useState([]);
  const [ridesError, setRidesError] = useState(null);
  const [vehicles, setVehicles] = useState([]);
  const [trust, setTrust] = useState(null);
  const [toasts, setToasts] = useState([]);

  const notify = useCallback((text, tone = 'green') => {
    const id = Math.random().toString(36).slice(2);
    setToasts((t) => [...t, { id, text, tone }]);
    setTimeout(() => setToasts((t) => t.filter((x) => x.id !== id)), 4500);
  }, []);

  const loadRides = useCallback(async () => {
    try {
      const list = await api.myRides(driverId);
      list.sort((a, b) => new Date(b.departureDatetime) - new Date(a.departureDatetime));
      setRides(list);
      setRidesError(null);
    } catch (e) {
      setRidesError(e.message);
    }
  }, [driverId]);

  const loadVehicles = useCallback(async () => {
    try {
      setVehicles(await api.vehicles(driverId));
    } catch {
      setVehicles([]);
    }
  }, [driverId]);

  // Quand on change de conducteur : on repart de zéro
  useEffect(() => {
    setRides([]);
    setVehicles([]);
    setTrust(null);
    api.trustScore(driverId).then(setTrust).catch(() => setTrust(null));
    loadVehicles();
  }, [driverId, loadVehicles]);

  // Rafraîchissement automatique : les événements asynchrones (réservations, incidents)
  // font changer le nombre de places et le statut des trajets.
  useEffect(() => {
    loadRides();
    const t = setInterval(loadRides, 8000);
    return () => clearInterval(t);
  }, [loadRides]);

  const active = rides.filter((r) => ACTIVE.includes(r.status)).length;
  const [title, subtitle] = HERO[tab];

  return (
    <div className="app">
      <header className="topbar">
        <div className="brand">
          <span className="logo"><i className="ti ti-car" /></span>
          <span>Road<b>Mates</b></span>
          <small>Conducteur</small>
        </div>
        <nav className="tabs">
          <button className={tab === 'rides' ? 'on' : ''} onClick={() => setTab('rides')}>
            <i className="ti ti-route" /> Mes trajets
            {active > 0 && <span className="count">{active}</span>}
          </button>
          <button className={tab === 'publish' ? 'on' : ''} onClick={() => setTab('publish')}>
            <i className="ti ti-circle-plus" /> Publier
          </button>
          <button className={tab === 'vehicles' ? 'on' : ''} onClick={() => setTab('vehicles')}>
            <i className="ti ti-car" /> Véhicules
          </button>
        </nav>
        <div className="right">
          <label className="who">
            <i className="ti ti-steering-wheel" />
            <select value={driverId} onChange={(e) => setDriverId(e.target.value)}>
              {DRIVERS.map((d) => <option key={d.id} value={d.id}>{d.name}</option>)}
            </select>
          </label>
        </div>
      </header>

      <section className="hero">
        <h1>{title}</h1>
        <p>{subtitle}</p>
      </section>

      <main className="content">
        {tab === 'rides' && (
          <MyRides
            driverId={driverId}
            rides={rides}
            error={ridesError}
            trust={trust}
            notify={notify}
            reload={loadRides}
            goPublish={() => setTab('publish')}
          />
        )}
        {tab === 'publish' && (
          <PublishRide
            driverId={driverId}
            vehicles={vehicles}
            notify={notify}
            goVehicles={() => setTab('vehicles')}
            onPublished={() => { loadRides(); setTab('rides'); }}
          />
        )}
        {tab === 'vehicles' && (
          <Vehicles driverId={driverId} vehicles={vehicles} notify={notify} reload={loadVehicles} />
        )}
      </main>

      <Toasts toasts={toasts} />
    </div>
  );
}

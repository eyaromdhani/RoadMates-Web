import { useEffect, useState } from 'react';
import { api } from '../api.js';
import { localInput, toApiDate, money } from '../format.js';

// Départ par défaut : demain à 08:00
function defaultDeparture() {
  const d = new Date();
  d.setDate(d.getDate() + 1);
  d.setHours(8, 0, 0, 0);
  return localInput(d);
}

export default function PublishRide({ driverId, vehicles, notify, goVehicles, onPublished }) {
  const [form, setForm] = useState({
    fromCity: '', toCity: '', departure: defaultDeparture(), seatsTotal: 3, pricePerSeat: '', vehicleId: '',
  });
  const [busy, setBusy] = useState(false);

  const set = (k, v) => setForm((f) => ({ ...f, [k]: v }));
  const vehicle = vehicles.find((v) => String(v.id) === String(form.vehicleId));
  const maxSeats = vehicle?.seatsCount ?? 8;

  // Sélectionne automatiquement le premier véhicule et limite les places à sa capacité
  useEffect(() => {
    if (vehicles.length && !vehicles.some((v) => String(v.id) === String(form.vehicleId))) {
      set('vehicleId', String(vehicles[0].id));
    }
  }, [vehicles]); // eslint-disable-line react-hooks/exhaustive-deps

  useEffect(() => {
    if (Number(form.seatsTotal) > maxSeats) set('seatsTotal', maxSeats);
  }, [maxSeats]); // eslint-disable-line react-hooks/exhaustive-deps

  const minDeparture = localInput(new Date(Date.now() + 30 * 60000));
  const potential = Number(form.seatsTotal || 0) * Number(form.pricePerSeat || 0);

  async function submit(e) {
    e.preventDefault();
    setBusy(true);
    try {
      const ride = await api.publishRide(driverId, {
        fromCity: form.fromCity.trim(),
        toCity: form.toCity.trim(),
        departureDatetime: toApiDate(form.departure),
        seatsTotal: Number(form.seatsTotal),
        pricePerSeat: Number(form.pricePerSeat),
        vehicle: { id: Number(form.vehicleId) },
      });
      notify(`Trajet publié : ${ride.fromCity} → ${ride.toCity}`, 'green');
      onPublished();
    } catch (err) {
      notify(err.message, 'red');
    } finally {
      setBusy(false);
    }
  }

  if (vehicles.length === 0) {
    return (
      <div className="empty form">
        <i className="ti ti-car-off" />
        <h3>Ajoutez d’abord un véhicule</h3>
        <p>Un trajet doit être rattaché à l’un de vos véhicules.</p>
        <button className="primary" onClick={goVehicles}><i className="ti ti-plus" /> Ajouter un véhicule</button>
      </div>
    );
  }

  return (
    <form className="form" onSubmit={submit}>
      <h2>Nouveau trajet</h2>
      <p className="sub">Le départ doit être dans au moins 30 minutes.</p>
      <div className="form-grid">
        <label>Ville de départ
          <input required value={form.fromCity} onChange={(e) => set('fromCity', e.target.value)} placeholder="Tunis" />
        </label>
        <label>Ville d’arrivée
          <input required value={form.toCity} onChange={(e) => set('toCity', e.target.value)} placeholder="Sfax" />
        </label>
        <label>Date et heure de départ
          <input type="datetime-local" required min={minDeparture} value={form.departure}
            onChange={(e) => set('departure', e.target.value)} />
        </label>
        <label>Véhicule
          <select value={form.vehicleId} onChange={(e) => set('vehicleId', e.target.value)}>
            {vehicles.map((v) => (
              <option key={v.id} value={v.id}>{v.brand} {v.model} · {v.plateNumber} · {v.seatsCount} places</option>
            ))}
          </select>
        </label>
        <label>Places proposées (max {maxSeats})
          <input type="number" min="1" max={maxSeats} required value={form.seatsTotal}
            onChange={(e) => set('seatsTotal', e.target.value)} />
        </label>
        <label>Prix par place (DT)
          <input type="number" min="0.5" step="0.5" required value={form.pricePerSeat}
            onChange={(e) => set('pricePerSeat', e.target.value)} placeholder="15" />
        </label>
      </div>
      <div className="form-actions">
        <span className="total">Recette maximale : <b>{money(potential)}</b></span>
        <button className="primary" disabled={busy}>
          <i className={`ti ${busy ? 'ti-loader-2 spin' : 'ti-circle-plus'}`} /> Publier le trajet
        </button>
      </div>
    </form>
  );
}

import { useState } from 'react';
import { api } from '../api.js';

const EMPTY = { brand: '', model: '', color: '', plateNumber: '', seatsCount: 4 };

export default function Vehicles({ driverId, vehicles, notify, reload }) {
  const [adding, setAdding] = useState(false);

  async function create(data) {
    try {
      await api.createVehicle({ ...data, ownerId: driverId });
      notify('Véhicule ajouté', 'green');
      setAdding(false);
      await reload();
    } catch (e) {
      notify(e.message, 'red');
    }
  }

  return (
    <>
      <div className="filters" style={{ marginTop: 0 }}>
        <button className="primary" onClick={() => setAdding((v) => !v)}>
          <i className={`ti ${adding ? 'ti-x' : 'ti-plus'}`} /> {adding ? 'Fermer' : 'Ajouter un véhicule'}
        </button>
        <button className="refresh" onClick={reload} aria-label="Rafraîchir"><i className="ti ti-refresh" /></button>
      </div>

      {adding && <VehicleForm title="Nouveau véhicule" initial={EMPTY} submitLabel="Ajouter" onSubmit={create} onCancel={() => setAdding(false)} />}

      {vehicles.length === 0 && !adding && (
        <div className="empty">
          <i className="ti ti-car-off" />
          <h3>Aucun véhicule</h3>
          <p>Ajoutez votre premier véhicule pour pouvoir publier des trajets.</p>
        </div>
      )}

      <div className="grid">
        {vehicles.map((v, i) => (
          <VehicleCard key={v.id} vehicle={v} index={i} notify={notify} reload={reload} />
        ))}
      </div>
    </>
  );
}

function VehicleCard({ vehicle: v, index, notify, reload }) {
  const [editing, setEditing] = useState(false);
  const [askDelete, setAskDelete] = useState(false);
  const [busy, setBusy] = useState(false);

  async function save(data) {
    try {
      await api.updateVehicle(v.id, data);
      notify('Véhicule modifié', 'green');
      setEditing(false);
      await reload();
    } catch (e) {
      notify(e.message, 'red');
    }
  }

  async function remove() {
    setBusy(true);
    try {
      await api.deleteVehicle(v.id);
      notify('Véhicule supprimé', 'green');
      await reload();
    } catch {
      notify('Suppression impossible : ce véhicule est sans doute utilisé par un trajet', 'red');
    } finally {
      setBusy(false);
      setAskDelete(false);
    }
  }

  if (editing) {
    return (
      <VehicleForm title={`Modifier ${v.brand} ${v.model}`} initial={v} submitLabel="Enregistrer"
        onSubmit={save} onCancel={() => setEditing(false)} />
    );
  }

  return (
    <article className="ride vehicle" style={{ animationDelay: `${index * 60}ms` }}>
      <div className="vehicle-head">
        <div>
          <h3>{v.brand} {v.model}</h3>
          <div className="meta" style={{ margin: 0 }}>
            <span><i className="ti ti-palette" /> {v.color || '—'}</span>
            <span><i className="ti ti-armchair" /> {v.seatsCount} places</span>
          </div>
        </div>
        <span className="plate"><i className="ti ti-hash" />{v.plateNumber}</span>
      </div>

      {askDelete ? (
        <div className="confirm-box">
          <p><i className="ti ti-alert-triangle" /> Supprimer ce véhicule ?</p>
          <div className="row">
            <button className="ghost" onClick={() => setAskDelete(false)}>Garder</button>
            <button className="danger" onClick={remove} disabled={busy}>
              {busy && <i className="ti ti-loader-2 spin" />} Oui, supprimer
            </button>
          </div>
        </div>
      ) : (
        <div className="ride-actions wrap" style={{ marginTop: 14 }}>
          <button className="ghost mini" onClick={() => setEditing(true)}><i className="ti ti-pencil" /> Modifier</button>
          <button className="ghost mini warn" onClick={() => setAskDelete(true)}><i className="ti ti-trash" /> Supprimer</button>
        </div>
      )}
    </article>
  );
}

function VehicleForm({ title, initial, submitLabel, onSubmit, onCancel }) {
  const [f, setF] = useState({
    brand: initial.brand ?? '', model: initial.model ?? '', color: initial.color ?? '',
    plateNumber: initial.plateNumber ?? '', seatsCount: initial.seatsCount ?? 4,
  });
  const [busy, setBusy] = useState(false);
  const set = (k, v) => setF((x) => ({ ...x, [k]: v }));

  async function submit(e) {
    e.preventDefault();
    setBusy(true);
    await onSubmit({ ...f, seatsCount: Number(f.seatsCount) });
    setBusy(false);
  }

  return (
    <form className="form" onSubmit={submit} style={{ marginBottom: 16 }}>
      <h2>{title}</h2>
      <p className="sub">Le véhicule vous appartient : il ne sera utilisable que pour vos trajets.</p>
      <div className="form-grid">
        <label>Marque
          <input required value={f.brand} onChange={(e) => set('brand', e.target.value)} placeholder="Peugeot" />
        </label>
        <label>Modèle
          <input required value={f.model} onChange={(e) => set('model', e.target.value)} placeholder="208" />
        </label>
        <label>Couleur
          <input value={f.color} onChange={(e) => set('color', e.target.value)} placeholder="Gris" />
        </label>
        <label>Plaque d’immatriculation
          <input required value={f.plateNumber} onChange={(e) => set('plateNumber', e.target.value)} placeholder="123 TUN 4567" />
        </label>
        <label>Nombre de places
          <input type="number" min="1" max="9" required value={f.seatsCount} onChange={(e) => set('seatsCount', e.target.value)} />
        </label>
      </div>
      <div className="form-actions">
        <button type="button" className="ghost" onClick={onCancel}>Annuler</button>
        <button className="primary" disabled={busy}>
          <i className={`ti ${busy ? 'ti-loader-2 spin' : 'ti-device-floppy'}`} /> {submitLabel}
        </button>
      </div>
    </form>
  );
}

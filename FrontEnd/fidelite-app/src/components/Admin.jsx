import { useState } from 'react';
import { api } from '../api.js';
import { CONDITIONS, money } from '../format.js';

const DEMO_REWARDS = [
  { name: 'Crédit 5 DT', pointsCost: 50, creditAmountDT: 5, active: true },
  { name: 'Crédit 10 DT', pointsCost: 100, creditAmountDT: 10, active: true },
  { name: 'Crédit 25 DT', pointsCost: 250, creditAmountDT: 25, active: true },
];
const DEMO_BADGES = [
  { code: 'FIRST_RIDE', name: 'Premier trajet', description: 'Terminer votre premier trajet', conditionType: 'RIDES_COMPLETED', threshold: 1 },
  { code: 'ROAD_REGULAR', name: 'Habitué de la route', description: 'Terminer 10 trajets', conditionType: 'RIDES_COMPLETED', threshold: 10 },
  { code: 'VOICE', name: 'Voix de la communauté', description: 'Publier 3 avis', conditionType: 'REVIEWS_SUBMITTED', threshold: 3 },
  { code: 'CENTURION', name: 'Centurion', description: 'Atteindre 100 points', conditionType: 'POINTS_REACHED', threshold: 100 },
];

const EMPTY_REWARD = { name: '', pointsCost: '', creditAmountDT: '', active: true };
const EMPTY_BADGE = { code: '', name: '', description: '', conditionType: 'RIDES_COMPLETED', threshold: '' };

export default function Admin({ rewards, badges, error, notify, reload }) {
  const [busy, setBusy] = useState(false);

  async function seed() {
    setBusy(true);
    try {
      for (const r of DEMO_REWARDS) await api.createReward(r);
      for (const b of DEMO_BADGES) await api.createBadge(b);
      notify('Catalogue de démonstration chargé', 'green');
      await reload();
    } catch (e) {
      notify(e.message, 'red');
      await reload();
    } finally {
      setBusy(false);
    }
  }

  if (error) {
    return <div className="alert"><i className="ti ti-plug-connected-x" /> {error} — le Gateway et Fidélité sont-ils démarrés ?</div>;
  }

  return (
    <>
      {rewards.length === 0 && badges.length === 0 && (
        <div className="empty">
          <i className="ti ti-database-off" />
          <h3>Le catalogue est vide</h3>
          <p>Chargez des récompenses et des badges d’exemple pour tester tout de suite, ou créez les vôtres ci-dessous.</p>
          <button className="primary" onClick={seed} disabled={busy}>
            {busy ? <i className="ti ti-loader-2 spin" /> : <i className="ti ti-wand" />} Charger le catalogue de démonstration
          </button>
        </div>
      )}
      <RewardsAdmin rewards={rewards} notify={notify} reload={reload} />
      <BadgesAdmin badges={badges} notify={notify} reload={reload} />
    </>
  );
}

function useCrud(empty, { create, update, remove, okLabel }, notify, reload) {
  const [form, setForm] = useState(empty);
  const [editing, setEditing] = useState(null);
  const [busy, setBusy] = useState(false);

  const set = (k) => (e) => setForm((f) => ({ ...f, [k]: e.target.type === 'checkbox' ? e.target.checked : e.target.value }));
  const reset = () => { setForm(empty); setEditing(null); };

  async function run(fn, msg) {
    setBusy(true);
    try { await fn(); notify(msg, 'green'); await reload(); return true; }
    catch (e) { notify(e.message, 'red'); return false; }
    finally { setBusy(false); }
  }

  const submit = async (payload) => {
    const ok = await run(() => (editing ? update(editing, payload) : create(payload)),
      editing ? `${okLabel} modifié` : `${okLabel} créé`);
    if (ok) reset();
  };
  const del = (id) => run(() => remove(id), `${okLabel} supprimé`);
  return { form, setForm, set, editing, setEditing, reset, busy, submit, del, run };
}

function RewardsAdmin({ rewards, notify, reload }) {
  const c = useCrud(EMPTY_REWARD, {
    create: api.createReward, update: api.updateReward, remove: api.deleteReward, okLabel: 'Récompense',
  }, notify, reload);

  const edit = (r) => { c.setEditing(r.id); c.setForm({ name: r.name, pointsCost: r.pointsCost, creditAmountDT: r.creditAmountDT, active: r.active }); };
  const submit = (e) => {
    e.preventDefault();
    c.submit({
      name: c.form.name.trim(), pointsCost: Number(c.form.pointsCost),
      creditAmountDT: Number(String(c.form.creditAmountDT).replace(',', '.')), active: c.form.active,
    });
  };
  const valid = c.form.name.trim() && Number(c.form.pointsCost) > 0 && Number(c.form.creditAmountDT) > 0;

  return (
    <>
      <h2 className="section">Récompenses</h2>
      <div className="list">
        {rewards.length === 0 && <p className="muted">Aucune récompense.</p>}
        {rewards.map((r) => (
          <div key={r.id} className="row-item">
            <div>
              <b>{r.name}</b>
              <small>{r.pointsCost} pts → {money(r.creditAmountDT)}</small>
            </div>
            <span className={`badge ${r.active ? 'green' : 'gray'}`}>{r.active ? 'Active' : 'Inactive'}</span>
            <div className="row-actions">
              <button className="ghost mini" onClick={() => c.run(() => api.updateReward(r.id, { ...r, active: !r.active }), r.active ? 'Récompense désactivée' : 'Récompense activée')} disabled={c.busy}>
                {r.active ? 'Désactiver' : 'Activer'}
              </button>
              <button className="ghost mini" onClick={() => edit(r)}><i className="ti ti-pencil" /></button>
              <button className="ghost mini warn" onClick={() => c.del(r.id)} disabled={c.busy} aria-label="Supprimer"><i className="ti ti-trash" /></button>
            </div>
          </div>
        ))}
      </div>

      <form className="form spaced" onSubmit={submit}>
        <h2>{c.editing ? 'Modifier la récompense' : 'Nouvelle récompense'}</h2>
        <p className="sub">Une récompense déjà échangée ne peut pas être supprimée : désactivez-la plutôt.</p>
        <div className="form-grid">
          <label className="span2">Nom<input value={c.form.name} onChange={c.set('name')} placeholder="Crédit 10 DT" /></label>
          <label>Coût en points<input type="number" min="1" value={c.form.pointsCost} onChange={c.set('pointsCost')} /></label>
          <label>Crédit en DT<input inputMode="decimal" value={c.form.creditAmountDT} onChange={c.set('creditAmountDT')} /></label>
          <label className="check"><input type="checkbox" checked={c.form.active} onChange={c.set('active')} /> Disponible à l’échange</label>
        </div>
        <div className="form-actions">
          {c.editing && <button type="button" className="ghost" onClick={c.reset}>Annuler</button>}
          <button className="primary" disabled={!valid || c.busy}>
            <i className={`ti ${c.editing ? 'ti-device-floppy' : 'ti-plus'}`} /> {c.editing ? 'Enregistrer' : 'Ajouter la récompense'}
          </button>
        </div>
      </form>
    </>
  );
}

function BadgesAdmin({ badges, notify, reload }) {
  const c = useCrud(EMPTY_BADGE, {
    create: api.createBadge, update: api.updateBadge, remove: api.deleteBadge, okLabel: 'Badge',
  }, notify, reload);

  const edit = (b) => {
    c.setEditing(b.id);
    c.setForm({ code: b.code, name: b.name, description: b.description ?? '', conditionType: b.conditionType, threshold: b.threshold });
  };
  const submit = (e) => {
    e.preventDefault();
    c.submit({ ...c.form, code: c.form.code.trim().toUpperCase(), name: c.form.name.trim(), threshold: Number(c.form.threshold) });
  };
  const valid = c.form.code.trim() && c.form.name.trim() && Number(c.form.threshold) > 0;

  return (
    <>
      <h2 className="section">Badges</h2>
      <div className="list">
        {badges.length === 0 && <p className="muted">Aucun badge.</p>}
        {badges.map((b) => (
          <div key={b.id} className="row-item">
            <div>
              <b>{b.name} <span className="code">{b.code}</span></b>
              <small>{b.description} · à partir de {b.threshold} {CONDITIONS[b.conditionType]?.unit}</small>
            </div>
            <span />
            <div className="row-actions">
              <button className="ghost mini" onClick={() => edit(b)}><i className="ti ti-pencil" /></button>
              <button className="ghost mini warn" onClick={() => c.del(b.id)} disabled={c.busy} aria-label="Supprimer"><i className="ti ti-trash" /></button>
            </div>
          </div>
        ))}
      </div>

      <form className="form spaced" onSubmit={submit}>
        <h2>{c.editing ? 'Modifier le badge' : 'Nouveau badge'}</h2>
        <p className="sub">Le badge est attribué automatiquement quand le seuil est atteint.</p>
        <div className="form-grid">
          <label>Code (unique)<input value={c.form.code} onChange={c.set('code')} placeholder="FIRST_RIDE" /></label>
          <label>Nom<input value={c.form.name} onChange={c.set('name')} /></label>
          <label className="span2">Description<input value={c.form.description} onChange={c.set('description')} /></label>
          <label>Condition
            <select value={c.form.conditionType} onChange={c.set('conditionType')}>
              {Object.entries(CONDITIONS).map(([k, v]) => <option key={k} value={k}>{v.label}</option>)}
            </select>
          </label>
          <label>Seuil<input type="number" min="1" value={c.form.threshold} onChange={c.set('threshold')} /></label>
        </div>
        <div className="form-actions">
          {c.editing && <button type="button" className="ghost" onClick={c.reset}>Annuler</button>}
          <button className="primary" disabled={!valid || c.busy}>
            <i className={`ti ${c.editing ? 'ti-device-floppy' : 'ti-plus'}`} /> {c.editing ? 'Enregistrer' : 'Ajouter le badge'}
          </button>
        </div>
      </form>
    </>
  );
}

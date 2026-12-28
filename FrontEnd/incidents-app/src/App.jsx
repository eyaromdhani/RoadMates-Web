import { useEffect, useState } from 'react'
import { api } from './api'
import './App.css'

export default function App() {
    const [page, setPage] = useState('sos')

    return (
        <div className="app-shell">
            <header className="hero">
                <p className="eyebrow">ROADMATES · ESPACE SÉCURITÉ</p>
                <h1>La sécurité du trajet, <span>en priorité.</span></h1>
                <p>Signalez un incident ou prévenez le conducteur en cas d’urgence.</p>
            </header>
            <nav className="tabs">
                <button className={page === 'sos' ? 'active' : ''} onClick={() => setPage('sos')}>Alerte SOS</button>
                <button className={page === 'incidents' ? 'active' : ''} onClick={() => setPage('incidents')}>Incidents & priorité</button>
            </nav>
            <main>{page === 'sos' ? <SosPanel /> : <IncidentPanel />}</main>
            <footer>ROADMATES · Architecture Web Distribuée</footer>
        </div>
    )
}

function SosPanel() {
    const [form, setForm] = useState({ userId: '6', tripId: '1', latitude: '36.8', longitude: '10.18', message: '' })
    const [alert, setAlert] = useState(null)
    const [driverId, setDriverId] = useState('')
    const [notification, setNotification] = useState(null)
    const [busy, setBusy] = useState(false)
    const [error, setError] = useState('')

    function change(name, value) {
        setForm((current) => ({ ...current, [name]: value }))
    }

    async function submit(event) {
        event.preventDefault()
        setBusy(true)
        setError('')
        setAlert(null)
        setNotification(null)
        setDriverId('')
        try {
            const created = await api.createSos({
                userId: Number(form.userId),
                tripId: form.tripId.trim() ? Number(form.tripId) : null,
                latitude: Number(form.latitude),
                longitude: Number(form.longitude),
                message: form.message,
            })
            setAlert(created)
            if (created.tripId) {
                try {
                    const ride = await api.ride(created.tripId)
                    if (!ride?.driverId) throw new Error('Conducteur introuvable pour ce trajet.')
                    setDriverId(String(ride.driverId))
                } catch (err) {
                    setError(`SOS créé, mais recherche du conducteur impossible : ${err.message}`)
                }
            }
        } catch (err) {
            setError(err.message)
        } finally {
            setBusy(false)
        }
    }

    async function checkNotification() {
        if (!driverId || !alert) return
        setError('')
        try {
            const list = await api.notifications(driverId)
            const found = (Array.isArray(list) ? list : []).find((item) =>
                item.type === 'SOS_TRIGGERED' && String(item.refId) === String(alert.id))
            if (found) setNotification(found)
            else setError('Notification pas encore reçue. Attends quelques secondes et réessaie.')
        } catch (err) {
            setError(err.message)
        }
    }

    return (
        <section className="panel">
            <div>
                <p className="eyebrow">ASSISTANCE IMMÉDIATE</p>
                <h2>Déclencher une alerte SOS</h2>
                <p className="intro">L’alerte est enregistrée. Si tu indiques un trajet, son conducteur recevra une notification.</p>
                <form onSubmit={submit}>
                    <div className="row">
                        <label>Identifiant utilisateur<input type="number" min="1" required value={form.userId} onChange={(e) => change('userId', e.target.value)} /></label>
                        <label>Trajet (facultatif)<input type="number" min="1" value={form.tripId} onChange={(e) => change('tripId', e.target.value)} /></label>
                    </div>
                    <div className="row">
                        <label>Latitude<input type="number" step="any" min="-90" max="90" required value={form.latitude} onChange={(e) => change('latitude', e.target.value)} /></label>
                        <label>Longitude<input type="number" step="any" min="-180" max="180" required value={form.longitude} onChange={(e) => change('longitude', e.target.value)} /></label>
                    </div>
                    <label>Message<textarea rows="3" value={form.message} onChange={(e) => change('message', e.target.value)} placeholder="Décris brièvement la situation" /></label>
                    <button className="primary" disabled={busy}>{busy ? 'Envoi en cours…' : 'Déclencher le SOS'}</button>
                </form>
            </div>
            <aside className="result">
                <p className="eyebrow">SUIVI DE L’ALERTE</p>
                {!alert ? <p className="muted">Le résultat apparaîtra ici après l’envoi.</p> : (
                    <>
                        <p className="success">Alerte #{alert.id} enregistrée · {alert.status}</p>
                        {alert.tripId ? <p>Conducteur : {driverId || 'recherche…'}</p> : <p>Aucun trajet : aucune notification conducteur n’est attendue.</p>}
                        {driverId && <button className="secondary" onClick={checkNotification}>Vérifier la notification</button>}
                        {notification && <div className="proof"><b>{notification.type}</b><p>{notification.content}</p><small>Référence SOS : {notification.refId}</small></div>}
                    </>
                )}
                {error && <p className="error">{error}</p>}
            </aside>
        </section>
    )
}

function IncidentPanel() {
    const [form, setForm] = useState({ type: 'ACCIDENT', severity: 'HIGH', description: '', latitude: '36.8', longitude: '10.18', tripId: '1', reporterId: '6' })
    const [incidents, setIncidents] = useState([])
    const [priorities, setPriorities] = useState({})
    const [error, setError] = useState('')
    const [busy, setBusy] = useState(false)

    async function loadIncidents() {
        try {
            const result = await api.incidents()
            setIncidents(Array.isArray(result) ? result : [])
            setError('')
        } catch (err) {
            setError(err.message)
        }
    }

    useEffect(() => { loadIncidents() }, [])

    function change(name, value) {
        setForm((current) => ({ ...current, [name]: value }))
    }

    async function submit(event) {
        event.preventDefault()
        setBusy(true)
        setError('')
        try {
            await api.reportIncident({
                ...form,
                latitude: Number(form.latitude), longitude: Number(form.longitude),
                tripId: Number(form.tripId), reporterId: Number(form.reporterId),
            })
            setForm((current) => ({ ...current, description: '' }))
            await loadIncidents()
        } catch (err) {
            setError(err.message)
        } finally {
            setBusy(false)
        }
    }

    async function analyze(id) {
        setError('')
        try {
            const result = await api.priority(id)
            setPriorities((current) => ({ ...current, [id]: result }))
        } catch (err) {
            setError(err.message)
        }
    }

    return (
        <section className="panel">
            <div>
                <p className="eyebrow">SIGNALEMENT COMMUNAUTAIRE</p>
                <h2>Déclarer un incident</h2>
                <p className="intro">Après le signalement, lance l’analyse métier pour obtenir un score de priorité.</p>
                <form onSubmit={submit}>
                    <div className="row">
                        <label>Type<select value={form.type} onChange={(e) => change('type', e.target.value)}>
                            <option value="ACCIDENT">Accident</option><option value="BREAKDOWN">Panne</option><option value="DELAY">Retard</option><option value="OTHER">Autre</option>
                        </select></label>
                        <label>Gravité<select value={form.severity} onChange={(e) => change('severity', e.target.value)}>
                            <option value="LOW">Faible</option><option value="MEDIUM">Modérée</option><option value="HIGH">Élevée</option><option value="CRITICAL">Critique</option>
                        </select></label>
                    </div>
                    <label>Description<textarea required rows="3" value={form.description} onChange={(e) => change('description', e.target.value)} /></label>
                    <div className="row">
                        <label>Trajet<input type="number" min="1" required value={form.tripId} onChange={(e) => change('tripId', e.target.value)} /></label>
                        <label>Identifiant déclarant<input type="number" min="1" required value={form.reporterId} onChange={(e) => change('reporterId', e.target.value)} /></label>
                    </div>
                    <div className="row">
                        <label>Latitude<input type="number" step="any" required value={form.latitude} onChange={(e) => change('latitude', e.target.value)} /></label>
                        <label>Longitude<input type="number" step="any" required value={form.longitude} onChange={(e) => change('longitude', e.target.value)} /></label>
                    </div>
                    <button className="primary" disabled={busy}>{busy ? 'Envoi…' : 'Envoyer le signalement'}</button>
                </form>
            </div>
            <aside className="result">
                <div className="result-heading"><p className="eyebrow">INCIDENTS SIGNALÉS</p><button className="text-button" onClick={loadIncidents}>Actualiser</button></div>
                {incidents.length === 0 ? <p className="muted">Aucun incident affiché pour le moment.</p> : incidents.map((incident) => (
                    <article className="incident" key={incident.id}>
                        <b>{incident.type} · {incident.severity}</b>
                        <p>{incident.description}</p>
                        <small>Trajet #{incident.tripId} · {incident.status}</small>
                        {priorities[incident.id] ? (
                            <div className="proof"><b>Priorité {priorities[incident.id].priorityLevel} · {priorities[incident.id].priorityScore}/100</b><p>{priorities[incident.id].recommendedAction}</p></div>
                        ) : <button className="secondary" onClick={() => analyze(incident.id)}>Analyser la priorité</button>}
                    </article>
                ))}
                {error && <p className="error">{error}</p>}
            </aside>
        </section>
    )
}
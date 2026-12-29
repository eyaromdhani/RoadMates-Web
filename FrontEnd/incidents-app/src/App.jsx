import { useEffect, useState } from 'react';
import { api } from './api';
import keycloak from './keycloak.js';
import RoadMatesNavbar from './components/RoadMatesNavbar.jsx';
import './App.css';

// ==================== AUTHENTIFICATION ====================

export default function App() {

    const isPassenger = keycloak.hasRealmRole('PASSAGER');
    const isDriver = keycloak.hasRealmRole('CONDUCTEUR');
    const isAdmin = keycloak.hasRealmRole('ADMIN');

    const userId = keycloak.tokenParsed?.roadmates_user_id;

    if (!keycloak.authenticated) {
        return (
            <div>
                <h2>Bienvenue sur RoadMates</h2>
                <button onClick={() => keycloak.login()}>
                    Se connecter
                </button>
            </div>
        );
    }

    if (!isPassenger && !isDriver && !isAdmin) {
        return <h2>Accès refusé</h2>;
    }

    if (!isAdmin && !userId) {
        return <h2>Identifiant utilisateur non configuré</h2>;
    }

    const numericId =
        /^[1-9][0-9]*$/.test(String(userId)) &&
        Number.isSafeInteger(Number(userId));

    return (
        <IncidentsApp
            userId={userId}
            canReport={isPassenger && numericId}
            isAdmin={isAdmin}
        />
    );
}

// ==================== INTERFACE PRINCIPALE ====================

function IncidentsApp({ userId, canReport, isAdmin }) {

    const [page, setPage] = useState(
        isAdmin ? 'admin' : canReport ? 'sos' : 'notifications'
    );

    return (
        <>
            <RoadMatesNavbar />

            <div className="app-shell">

                <header className="hero">
                    <h1>La sécurité du trajet, <span>en priorité.</span></h1>
                    <p>Signalez un incident ou prévenez le conducteur en cas d’urgence.</p>
                </header>

                <nav className="tabs">

                    {canReport && (
                        <>
                            <button
                                className={page === 'sos' ? 'active' : ''}
                                onClick={() => setPage('sos')}
                            >
                                Alerte SOS
                            </button>

                            <button
                                className={page === 'incidents' ? 'active' : ''}
                                onClick={() => setPage('incidents')}
                            >
                                Signaler un incident
                            </button>
                        </>
                    )}

                    {userId && !isAdmin && (
                        <button
                            className={page === 'notifications' ? 'active' : ''}
                            onClick={() => setPage('notifications')}
                        >
                            Mes notifications
                        </button>
                    )}

                    {isAdmin && (
                        <button
                            className={page === 'admin' ? 'active' : ''}
                            onClick={() => setPage('admin')}
                        >
                            Incidents & priorité
                        </button>
                    )}

                </nav>

                <main>

                    {page === 'sos' && canReport && (
                        <SosPanel userId={userId} />
                    )}

                    {page === 'incidents' && canReport && (
                        <IncidentPanel userId={userId} />
                    )}

                    {page === 'notifications' && userId && !isAdmin && (
                        <NotificationPanel userId={userId} />
                    )}

                    {page === 'admin' && isAdmin && (
                        <AdminPanel />
                    )}

                </main>

                <footer>
                    ROADMATES · Architecture Web Distribuée
                </footer>

            </div>
        </>
    );
}

// ==================== ALERTE SOS ====================

function SosPanel({ userId }) {

    const [form, setForm] = useState({
        tripId: '',
        latitude: '36.8',
        longitude: '10.18',
        message: ''
    });

    const [alert, setAlert] = useState(null);
    const [driverId, setDriverId] = useState('');
    const [busy, setBusy] = useState(false);
    const [error, setError] = useState('');

    function change(name, value) {
        setForm(current => ({ ...current, [name]: value }));
    }

    async function submit(event) {

        event.preventDefault();
        setBusy(true);
        setError('');
        setAlert(null);
        setDriverId('');

        try {

            const created = await api.createSos({
                userId: Number(userId),
                tripId: form.tripId.trim()
                    ? Number(form.tripId)
                    : null,
                latitude: Number(form.latitude),
                longitude: Number(form.longitude),
                message: form.message
            });

            setAlert(created);

            if (created.tripId) {
                try {
                    const ride = await api.ride(created.tripId);

                    if (ride?.driverId) {
                        setDriverId(String(ride.driverId));
                    }
                } catch (err) {
                    setError(
                        `SOS créé, mais recherche du conducteur impossible : ${err.message}`
                    );
                }
            }

        } catch (err) {
            setError(err.message);
        } finally {
            setBusy(false);
        }
    }

    return (
        <section className="panel">

            <div>
                <h2>Déclencher une alerte SOS</h2>

                <form onSubmit={submit}>

                    <div className="row">

                        <label>
                            Identifiant utilisateur
                            <input value={userId} readOnly />
                        </label>

                        <label>
                            Trajet (facultatif)
                            <input
                                type="number"
                                min="1"
                                value={form.tripId}
                                onChange={e =>
                                    change('tripId', e.target.value)
                                }
                            />
                        </label>

                    </div>

                    <div className="row">

                        <label>
                            Latitude
                            <input
                                type="number"
                                step="any"
                                min="-90"
                                max="90"
                                required
                                value={form.latitude}
                                onChange={e =>
                                    change('latitude', e.target.value)
                                }
                            />
                        </label>

                        <label>
                            Longitude
                            <input
                                type="number"
                                step="any"
                                min="-180"
                                max="180"
                                required
                                value={form.longitude}
                                onChange={e =>
                                    change('longitude', e.target.value)
                                }
                            />
                        </label>

                    </div>

                    <label>
                        Message
                        <textarea
                            rows="3"
                            value={form.message}
                            onChange={e =>
                                change('message', e.target.value)
                            }
                        />
                    </label>

                    <button className="primary" disabled={busy}>
                        {busy ? 'Envoi en cours…' : 'Déclencher le SOS'}
                    </button>

                </form>
            </div>

            <aside className="result">

                <h2>Suivi de l’alerte</h2>

                {alert ? (
                    <>
                        <p className="success">
                            Alerte #{alert.id} enregistrée
                        </p>

                        <p>Statut : {alert.status}</p>

                        {driverId && (
                            <p>Conducteur : {driverId}</p>
                        )}

                        {alert.tripId && (
                            <p>
                                Le conducteur peut vérifier la réception
                                dans son espace de notifications.
                            </p>
                        )}
                    </>
                ) : (
                    <p>Le résultat apparaîtra ici après l’envoi.</p>
                )}

                {error && <p className="error">{error}</p>}

            </aside>

        </section>
    );
}

// ==================== SIGNALEMENT ====================

function IncidentPanel({ userId }) {

    const [form, setForm] = useState({
        type: 'ACCIDENT',
        severity: 'HIGH',
        description: '',
        latitude: '36.8',
        longitude: '10.18',
        tripId: ''
    });

    const [created, setCreated] = useState(null);
    const [busy, setBusy] = useState(false);
    const [error, setError] = useState('');

    function change(name, value) {
        setForm(current => ({ ...current, [name]: value }));
    }

    async function submit(event) {

        event.preventDefault();
        setBusy(true);
        setError('');

        try {

            const incident = await api.reportIncident({
                ...form,
                latitude: Number(form.latitude),
                longitude: Number(form.longitude),
                tripId: Number(form.tripId),
                reporterId: Number(userId)
            });

            setCreated(incident);

            setForm(current => ({
                ...current,
                description: ''
            }));

        } catch (err) {
            setError(err.message);
        } finally {
            setBusy(false);
        }
    }

    return (

        <section className="panel">

            <div>

                <h2>Déclarer un incident</h2>

                <form onSubmit={submit}>

                    <div className="row">

                        <label>
                            Type
                            <select
                                value={form.type}
                                onChange={e => change('type', e.target.value)}
                            >
                                <option value="ACCIDENT">Accident</option>
                                <option value="BREAKDOWN">Panne</option>
                                <option value="DELAY">Retard</option>
                                <option value="OTHER">Autre</option>
                            </select>
                        </label>

                        <label>
                            Gravité
                            <select
                                value={form.severity}
                                onChange={e =>
                                    change('severity', e.target.value)
                                }
                            >
                                <option value="LOW">Faible</option>
                                <option value="MEDIUM">Modérée</option>
                                <option value="HIGH">Élevée</option>
                                <option value="CRITICAL">Critique</option>
                            </select>
                        </label>

                    </div>

                    <label>
                        Description
                        <textarea
                            required
                            rows="3"
                            value={form.description}
                            onChange={e =>
                                change('description', e.target.value)
                            }
                        />
                    </label>

                    <div className="row">

                        <label>
                            Trajet
                            <input
                                type="number"
                                min="1"
                                required
                                value={form.tripId}
                                onChange={e =>
                                    change('tripId', e.target.value)
                                }
                            />
                        </label>

                        <label>
                            Identifiant déclarant
                            <input value={userId} readOnly />
                        </label>

                    </div>

                    <div className="row">

                        <label>
                            Latitude
                            <input
                                type="number"
                                step="any"
                                min="-90"
                                max="90"
                                required
                                value={form.latitude}
                                onChange={e =>
                                    change('latitude', e.target.value)
                                }
                            />
                        </label>

                        <label>
                            Longitude
                            <input
                                type="number"
                                step="any"
                                min="-180"
                                max="180"
                                required
                                value={form.longitude}
                                onChange={e =>
                                    change('longitude', e.target.value)
                                }
                            />
                        </label>

                    </div>

                    <button className="primary" disabled={busy}>
                        {busy ? 'Envoi…' : 'Envoyer le signalement'}
                    </button>

                </form>

            </div>

            <aside className="result">

                <h2>Mon signalement</h2>

                {created ? (

                    <article className="incident">

                        <p className="success">
                            Incident enregistré
                        </p>

                        <b>{created.type} · {created.severity}</b>
                        <p>{created.description}</p>
                        <p>Statut : {created.status}</p>

                    </article>

                ) : (
                    <p>Aucun nouveau signalement.</p>
                )}

                {error && <p className="error">{error}</p>}

            </aside>

        </section>
    );
}

// ==================== NOTIFICATIONS ====================

function NotificationPanel({ userId }) {

    const [notifications, setNotifications] = useState([]);
    const [error, setError] = useState('');

    useEffect(() => {

        async function load() {
            try {
                const result = await api.notifications(userId);
                setNotifications(Array.isArray(result) ? result : []);
                setError('');
            } catch (err) {
                setError(err.message);
            }
        }

        load();

        const timer = setInterval(load, 5000);

        return () => clearInterval(timer);

    }, [userId]);

    return (

        <section className="panel">

            <div>

                <h2>Mes notifications</h2>

                {notifications.length === 0 && !error && (
                    <p>Aucune notification.</p>
                )}

                {notifications.map(notification => (

                    <article
                        className="incident"
                        key={notification.id}
                    >

                        <b>{notification.type}</b>
                        <p>{notification.content}</p>

                        {notification.refId && (
                            <small>
                                Référence : {notification.refId}
                            </small>
                        )}

                    </article>

                ))}

                {error && <p className="error">{error}</p>}

            </div>

        </section>
    );
}

// ==================== ADMINISTRATION ====================

function AdminPanel() {

    const [incidents, setIncidents] = useState([]);
    const [priorities, setPriorities] = useState({});
    const [error, setError] = useState('');

    async function loadIncidents() {

        try {

            const result = await api.incidents();
            setIncidents(Array.isArray(result) ? result : []);
            setError('');

        } catch (err) {
            setError(err.message);
        }
    }

    useEffect(() => {
        loadIncidents();
    }, []);

    async function analyze(id) {

        try {

            const result = await api.priority(id);

            setPriorities(current => ({
                ...current,
                [id]: result
            }));

        } catch (err) {
            setError(err.message);
        }
    }

    return (

        <section className="panel">

            <div>

                <h2>Administration des incidents</h2>

                <button
                    className="secondary"
                    onClick={loadIncidents}
                >
                    Actualiser
                </button>

                {incidents.length === 0 && !error && (
                    <p>Aucun incident enregistré.</p>
                )}

                {incidents.map(incident => (

                    <article className="incident" key={incident.id}>

                        <b>{incident.type} · {incident.severity}</b>

                        <p>{incident.description}</p>

                        <small>
                            Trajet #{incident.tripId} · {incident.status}
                        </small>

                        {priorities[incident.id] ? (

                            <div className="proof">

                                <b>
                                    Priorité {priorities[incident.id].priorityLevel}
                                </b>

                                <p>
                                    Score : {priorities[incident.id].priorityScore}/100
                                </p>

                                <p>
                                    {priorities[incident.id].recommendedAction}
                                </p>

                            </div>

                        ) : (

                            <button
                                className="secondary"
                                onClick={() => analyze(incident.id)}
                            >
                                Analyser la priorité
                            </button>

                        )}

                    </article>

                ))}

                {error && <p className="error">{error}</p>}

            </div>

        </section>
    );
}
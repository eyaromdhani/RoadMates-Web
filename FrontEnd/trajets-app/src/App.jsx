import { useCallback, useEffect, useState } from 'react';
import { api } from './api.js';
import MyRides from './components/MyRides.jsx';
import PublishRide from './components/PublishRide.jsx';
import Vehicles from './components/Vehicles.jsx';
import Toasts from './components/Toasts.jsx';
import { ACTIVE } from './format.js';
import keycloak from './keycloak.js';
import RoadMatesNavbar from './components/RoadMatesNavbar.jsx';

const HERO = {
    rides: [
        'Vos trajets',
        'Suivez vos trajets : modifiez, démarrez, terminez ou annulez en un clic.'
    ],
    publish: [
        'Publier un trajet',
        'Proposez vos places. Votre note et vos incidents sont vérifiés avant la publication.'
    ],
    vehicles: [
        'Vos véhicules',
        'Ajoutez les véhicules que vous utilisez pour vos trajets.'
    ],
};

// Déconnexion Keycloak
const logout = () => {
    return keycloak.logout({
        redirectUri: window.location.origin + '/'
    });
};

// ==================== AUTHENTIFICATION ====================

export default function App() {

    const driverId = keycloak.tokenParsed?.roadmates_user_id;

    const isDriver = keycloak.hasRealmRole('CONDUCTEUR');

    // Vérification de l'authentification
    if (!keycloak.authenticated) {
        return (
            <div style={{ padding: '40px', textAlign: 'center' }}>
                <h2>Bienvenue sur RoadMates</h2>
                <button onClick={() => keycloak.login()}>
                    Se connecter
                </button>
            </div>
        );
    }

    // Vérification du rôle
    if (!isDriver) {
        return (
            <div style={{ padding: '40px', textAlign: 'center' }}>
                <h2>Accès refusé</h2>
                <p>Cette interface est réservée aux conducteurs.</p>

                <button className="logout-btn" onClick={logout}>
                    Changer de compte
                </button>
            </div>
        );
    }

    // Vérification de l'identifiant métier UUID
    const uuidPattern =
        /^[0-9a-f]{8}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{12}$/i;

    if (typeof driverId !== 'string' || !uuidPattern.test(driverId)) {
        return (
            <div style={{ padding: '40px', textAlign: 'center' }}>
                <h2>Compte non configuré</h2>

                <p>
                    L'identifiant roadmates_user_id est absent ou invalide
                    dans le token Keycloak.
                </p>

                <button className="logout-btn" onClick={logout}>
                    Déconnexion
                </button>
            </div>
        );
    }

    // Affichage de l'interface du conducteur connecté
    return <DriverApp driverId={driverId} />;
}

// ==================== INTERFACE CONDUCTEUR ====================

function DriverApp({ driverId, fullName }) {

    const [tab, setTab] = useState('rides');
    const [rides, setRides] = useState([]);
    const [ridesError, setRidesError] = useState(null);
    const [vehicles, setVehicles] = useState([]);
    const [trust, setTrust] = useState(null);
    const [toasts, setToasts] = useState([]);

    const notify = useCallback((text, tone = 'green') => {

        const id = Math.random().toString(36).slice(2);

        setToasts((t) => [...t, { id, text, tone }]);

        setTimeout(() => {
            setToasts((t) => t.filter((x) => x.id !== id));
        }, 4500);

    }, []);

    // ==================== CHARGEMENT TRAJETS ====================

    const loadRides = useCallback(async () => {

        try {

            const list = await api.myRides(driverId);

            list.sort(
                (a, b) =>
                    new Date(b.departureDatetime) -
                    new Date(a.departureDatetime)
            );

            setRides(list);
            setRidesError(null);

        } catch (e) {

            setRidesError(e.message);

        }

    }, [driverId]);

    // ==================== CHARGEMENT VEHICULES ====================

    const loadVehicles = useCallback(async () => {

        try {

            setVehicles(await api.vehicles(driverId));

        } catch {

            setVehicles([]);

        }

    }, [driverId]);

    // Chargement des données du conducteur connecté
    useEffect(() => {

        setRides([]);
        setVehicles([]);
        setTrust(null);

        api.trustScore(driverId)
            .then(setTrust)
            .catch(() => setTrust(null));

        loadVehicles();

    }, [driverId, loadVehicles]);

    // Rafraîchissement automatique
    useEffect(() => {

        loadRides();

        const timer = setInterval(loadRides, 8000);

        return () => clearInterval(timer);

    }, [loadRides]);

    const active = rides.filter(
        (r) => ACTIVE.includes(r.status)
    ).length;

    const [title, subtitle] = HERO[tab];

    return (

        <div className="app">

            {/* ==================== NAVBAR COMMUNE ==================== */}

            <RoadMatesNavbar />

            {/* ==================== NAVIGATION TRAJETS ==================== */}

            <div className="topbar">

                <nav className="tabs">

                    <button
                        className={tab === 'rides' ? 'on' : ''}
                        onClick={() => setTab('rides')}
                    >
                        <i className="ti ti-route" />

                        Mes trajets

                        {active > 0 && (
                            <span className="count">{active}</span>
                        )}
                    </button>

                    <button
                        className={tab === 'publish' ? 'on' : ''}
                        onClick={() => setTab('publish')}
                    >
                        <i className="ti ti-circle-plus" />
                        Publier
                    </button>

                    <button
                        className={tab === 'vehicles' ? 'on' : ''}
                        onClick={() => setTab('vehicles')}
                    >
                        <i className="ti ti-car" />
                        Véhicules
                    </button>

                </nav>

            </div>

            {/* ==================== HERO ==================== */}

            <section className="hero">

                <h1>{title}</h1>
                <p>{subtitle}</p>

            </section>

            {/* ==================== CONTENU ==================== */}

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
                        onPublished={() => {
                            loadRides();
                            setTab('rides');
                        }}
                    />

                )}

                {tab === 'vehicles' && (

                    <Vehicles
                        driverId={driverId}
                        vehicles={vehicles}
                        notify={notify}
                        reload={loadVehicles}
                    />

                )}

            </main>

            <Toasts toasts={toasts} />

        </div>

    );

}
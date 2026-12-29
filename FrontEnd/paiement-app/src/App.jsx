import { useState } from 'react';

import PaymentTab from './components/PaymentTab.jsx';
import RoadMatesNavbar from './components/RoadMatesNavbar.jsx';
import keycloak from './keycloak.js';

// ==================== AUTHENTIFICATION ====================

export default function App() {

    const rawUserId =
        keycloak.tokenParsed?.roadmates_user_id;

    const userId = Number(rawUserId);

    const isPassenger =
        keycloak.hasRealmRole('PASSAGER');

    // Vérification de l'authentification
    if (!keycloak.authenticated) {
        configurePaymentAuth(keycloak);

        return (

            <div style={{
                padding: '40px',
                textAlign: 'center'
            }}>

                <h2>Bienvenue sur RoadMates</h2>

                <button onClick={() => keycloak.login()}>
                    Se connecter
                </button>

            </div>

        );

    }

    // Vérification du rôle
    if (!isPassenger) {

        return (

            <div className="app">

                <RoadMatesNavbar />

                <div style={{
                    padding: '40px',
                    textAlign: 'center'
                }}>

                    <h2>Accès refusé</h2>

                    <p>
                        Cette interface est réservée aux passagers.
                    </p>

                </div>

            </div>

        );

    }

    // Vérification de l'identifiant métier
    if (
        typeof rawUserId !== 'string' ||
        !/^[1-9][0-9]*$/.test(rawUserId) ||
        !Number.isSafeInteger(userId)
    ) {

        return (

            <div className="app">

                <RoadMatesNavbar />

                <div style={{
                    padding: '40px',
                    textAlign: 'center'
                }}>

                    <h2>Compte non configuré</h2>

                    <p>
                        L'identifiant roadmates_user_id est
                        absent ou invalide.
                    </p>

                </div>

            </div>

        );

    }

    return <PaymentApp userId={userId} />;

}

// ==================== INTERFACE PAIEMENT ====================

function PaymentApp({ userId }) {

    const [revision, setRevision] = useState(0);

    const refresh = () => {
        setRevision((n) => n + 1);
    };

    return (

        <div className="app">

            {/* Navbar globale */}

            <RoadMatesNavbar />

            {/* Navigation locale Paiement */}

            <div className="topbar">

                <span className="module">

                    <i
                        className="ti ti-wallet"
                        aria-hidden="true"
                    />

                    Paiement

                </span>

                <button
                    className="refresh"
                    onClick={refresh}
                    aria-label="Actualiser le portefeuille"
                    title="Actualiser"
                >

                    <i
                        className="ti ti-refresh"
                        aria-hidden="true"
                    />

                    Actualiser

                </button>

            </div>

            {/* Hero */}

            <section className="hero">

                <h1>Mon portefeuille</h1>

                <p>
                    Rechargez votre solde et suivez les paiements
                    et remboursements de vos trajets.
                </p>

            </section>

            {/* Contenu métier existant */}

            <main>

                <PaymentTab

                    key={userId}

                    userId={userId}

                    refreshKey={revision}

                    refresh={refresh}

                />

            </main>

        </div>

    );

}
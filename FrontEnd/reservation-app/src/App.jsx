import { useCallback, useEffect, useState } from 'react';
import { api } from './api.js';

import RideSearch from './components/RideSearch.jsx';
import MyBookings from './components/MyBookings.jsx';
import NotificationBell from './components/NotificationBell.jsx';
import Toasts from './components/Toasts.jsx';
import Wallet from './components/Wallet.jsx';

import PaymentTab from '../../paiement-app/src/components/PaymentTab.jsx';

import keycloak from './keycloak.js';
import RoadMatesNavbar from './components/RoadMatesNavbar.jsx';

const HERO = {

    rides: [
        'Où allez-vous aujourd’hui ?',
        'Trouvez un trajet, réservez votre place en un clic et confirmez avant la fin du blocage.'
    ],

    bookings: [
        'Vos réservations',
        'Suivez chaque réservation en temps réel : paiement, liste d’attente, annulation et fin du trajet.'
    ],

    payment: [
        'Mon portefeuille',
        'Rechargez votre solde et suivez les paiements et remboursements de vos trajets.'
    ],

};

// ==================== DECONNEXION ====================

const logout = () => {

    return keycloak.logout({
        redirectUri: window.location.origin + '/'
    });

};

// ==================== AUTHENTIFICATION ====================

export default function App() {

    const isPassenger = keycloak.hasRealmRole('PASSAGER');

    const rawPassengerId =
        keycloak.tokenParsed?.roadmates_user_id;

    const passengerId = Number(rawPassengerId);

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
    if (!isPassenger) {

        return (
            <div className="app">

                <RoadMatesNavbar />

                <div style={{ padding: '40px', textAlign: 'center' }}>

                    <h2>Accès refusé</h2>

                    <p>
                        Cette interface est réservée aux passagers.
                    </p>

                    <button className="rm-logout" onClick={logout}>
                        Changer de compte
                    </button>

                </div>

            </div>
        );

    }

    // Vérification de l'identifiant métier
    if (
        typeof rawPassengerId !== 'string' ||
        !/^[1-9][0-9]*$/.test(rawPassengerId) ||
        !Number.isSafeInteger(passengerId)
    ) {

        return (
            <div className="app">

                <RoadMatesNavbar />

                <div style={{ padding: '40px', textAlign: 'center' }}>

                    <h2>Compte non configuré</h2>

                    <p>
                        L'identifiant roadmates_user_id est absent
                        ou invalide dans le token Keycloak.
                    </p>

                    <button className="rm-logout" onClick={logout}>
                        Déconnexion
                    </button>

                </div>

            </div>
        );

    }

    // Afficher les données du passager connecté
    return <PassengerApp passengerId={passengerId} />;

}

// ==================== INTERFACE PASSAGER ====================

function PassengerApp({ passengerId }) {

    const [tab, setTab] = useState('rides');

    const [paymentRevision, setPaymentRevision] = useState(0);

    const [bookings, setBookings] = useState([]);

    const [bookingsError, setBookingsError] = useState(null);

    const [toasts, setToasts] = useState([]);

    // ==================== NOTIFICATIONS TOAST ====================

    const notify = useCallback((text, tone = 'green') => {

        const id = Math.random().toString(36).slice(2);

        setToasts((t) => [...t, { id, text, tone }]);

        setTimeout(() => {
            setToasts((t) => t.filter((x) => x.id !== id));
        }, 4500);

    }, []);

    // ==================== RESERVATIONS ====================

    const loadBookings = useCallback(async () => {

        try {

            const list = await api.myBookings(passengerId);

            list.sort(
                (a, b) =>
                    new Date(b.requestedAt) -
                    new Date(a.requestedAt)
            );

            setBookings(list);

            setBookingsError(null);

        } catch (e) {

            setBookingsError(e.message);

        }

    }, [passengerId]);

    // Rafraîchissement automatique des réservations
    useEffect(() => {

        loadBookings();

        const timer = setInterval(loadBookings, 8000);

        return () => clearInterval(timer);

    }, [loadBookings]);

    // Rafraîchissement du Wallet
    const walletKey = bookings
        .map(
            (b) =>
                `${b.id}:${b.status}:${b.amountPaid ?? 0}:${b.amountRefunded ?? 0}`
        )
        .join('|');

    const active = bookings.filter(
        (b) =>
            [
                'EN_ATTENTE',
                'CONFIRMEE',
                'LISTE_ATTENTE'
            ].includes(b.status)
    ).length;

    const [title, subtitle] = HERO[tab];

    return (

        <div className="app">

            {/* ==================== NAVBAR COMMUNE ==================== */}

            <RoadMatesNavbar />

            {/* ==================== NAVIGATION RESERVATION ==================== */}

            <div className="topbar">

                <nav className="tabs">

                    <button
                        className={tab === 'rides' ? 'on' : ''}
                        onClick={() => setTab('rides')}
                    >
                        <i className="ti ti-route" />

                        Trajets

                    </button>

                    <button
                        className={tab === 'bookings' ? 'on' : ''}
                        onClick={() => setTab('bookings')}
                    >
                        <i className="ti ti-ticket" />

                        Mes réservations

                        {active > 0 && (
                            <span className="count">{active}</span>
                        )}

                    </button>

                    <button
                        className={tab === 'payment' ? 'on' : ''}
                        aria-current={
                            tab === 'payment' ? 'page' : undefined
                        }
                        onClick={() => {

                            setTab('payment');

                            window.scrollTo(0, 0);

                        }}
                    >
                        <i
                            className="ti ti-wallet"
                            aria-hidden="true"
                        />

                        Paiement

                    </button>

                </nav>

                {/* Wallet et notification du passager connecté */}

                <div className="right">

                    {tab !== 'payment' && (

                        <Wallet
                            userId={passengerId}
                            refreshKey={walletKey}
                            notify={notify}
                        />

                    )}

                    <NotificationBell
                        userId={passengerId}
                    />

                </div>

            </div>

            {/* ==================== HERO ==================== */}

            <section className="hero">

                <h1>{title}</h1>

                <p>{subtitle}</p>

            </section>

            {/* ==================== CONTENU ==================== */}

            <main className="content">

                {/* Recherche des trajets */}

                {tab === 'rides' && (

                    <RideSearch

                        passengerId={passengerId}

                        notify={notify}

                        onBooked={() => {

                            loadBookings();

                            setTab('bookings');

                        }}

                    />

                )}

                {/* Réservations */}

                {tab === 'bookings' && (

                    <MyBookings

                        bookings={bookings}

                        error={bookingsError}

                        notify={notify}

                        reload={loadBookings}

                        goSearch={() => setTab('rides')}

                    />

                )}

                {/* Paiement et Wallet */}

                {tab === 'payment' && (

                    <PaymentTab

                        key={passengerId}

                        userId={passengerId}

                        bookings={bookings}

                        refreshKey={`${walletKey}:${paymentRevision}`}

                        refresh={() =>
                            setPaymentRevision((n) => n + 1)
                        }

                    />

                )}

            </main>

            <Toasts toasts={toasts} />

        </div>

    );

}
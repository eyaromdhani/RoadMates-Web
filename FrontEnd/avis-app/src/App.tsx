import { useCallback, useState } from 'react';
import AdminScreen from './components/screens/AdminScreen';
import MyReviewsScreen from './components/screens/MyReviewsScreen';
import RankedSearchScreen from './components/screens/RankedSearchScreen';
import ReputationScreen from './components/screens/ReputationScreen';
import NotificationBell from './components/shared/NotificationBell';
import Toasts, { type ToastItem } from './components/shared/Toasts';
import RoadMatesNavbar from './components/RoadMatesNavbar';
import keycloak from './keycloak';

type TabId = 'reviews' | 'reputation' | 'search' | 'admin';

const HERO: Record<TabId, [string, string]> = {
    reviews: [
        'Mes avis',
        'Déposez vos avis en attente et gérez vos avis publiés.',
    ],
    reputation: [
        'Réputation & Activité',
        'Votre score de confiance, les avis reçus et le suivi de vos trajets publiés.',
    ],
    search: [
        'Recherche classée par réputation',
        'Trouvez des trajets selon la fiabilité du conducteur.',
    ],
    admin: [
        'Administration & Démonstration',
        'Génération de droits, maintenance et supervision.',
    ],
};

const logout = () => keycloak.logout({
    redirectUri: window.location.origin + '/',
});

// ================= AUTHENTIFICATION =================

export default function App() {
    const isDriver = keycloak.hasRealmRole('CONDUCTEUR');
    const isPassenger = keycloak.hasRealmRole('PASSAGER');
    const isAdmin = keycloak.hasRealmRole('ADMIN');

    const userId = keycloak.tokenParsed?.roadmates_user_id;

    if (!keycloak.authenticated) {
        return (
            <div style={{ padding: 40, textAlign: 'center' }}>
                <h2>Bienvenue sur RoadMates</h2>
                <button onClick={() => keycloak.login()}>
                    Se connecter
                </button>
            </div>
        );
    }

    if (!isDriver && !isPassenger && !isAdmin) {
        return (
            <div style={{ padding: 40, textAlign: 'center' }}>
                <h2>Accès refusé</h2>
                <button onClick={logout}>Changer de compte</button>
            </div>
        );
    }

    const validUserId =
        typeof userId === 'string' && userId.trim() !== '';

    if (!validUserId && !isAdmin) {
        return (
            <div style={{ padding: 40, textAlign: 'center' }}>
                <h2>Compte non configuré</h2>
                <p>L'identifiant roadmates_user_id est absent.</p>
                <button onClick={logout}>Déconnexion</button>
            </div>
        );
    }

    return (
        <AvisApp
            userId={validUserId ? userId : ''}
            isAdmin={isAdmin}
        />
    );
}

// ================= INTERFACE AVIS =================

function AvisApp({
                     userId,
                     isAdmin,
                 }: {
    userId: string;
    isAdmin: boolean;
}) {
    const [tab, setTab] = useState<TabId>(
        isAdmin ? 'admin' : 'reviews'
    );

    const [toasts, setToasts] = useState<ToastItem[]>([]);
    const [refreshTick, setRefreshTick] = useState(0);

    const notify = useCallback((
        text: string,
        tone: 'green' | 'red' | 'amber' = 'green'
    ) => {
        const id = Math.random().toString(36).slice(2);

        setToasts(prev => [...prev, { id, text, tone }]);

        setTimeout(() => {
            setToasts(prev => prev.filter(x => x.id !== id));
        }, 4500);
    }, []);

    const [title, subtitle] = HERO[tab];

    return (
        <div className="app">

            <RoadMatesNavbar />

            <div className="topbar">
                <nav className="tabs" aria-label="Navigation Avis">

                    {userId && (
                        <>
                            <button
                                className={tab === 'reviews' ? 'on' : ''}
                                onClick={() => setTab('reviews')}
                            >
                                <i className="ti ti-star" /> Mes avis
                            </button>

                            <button
                                className={tab === 'reputation' ? 'on' : ''}
                                onClick={() => setTab('reputation')}
                            >
                                <i className="ti ti-award" />
                                Réputation & Activité
                            </button>
                        </>
                    )}

                    <button
                        className={tab === 'search' ? 'on' : ''}
                        onClick={() => setTab('search')}
                    >
                        <i className="ti ti-search" />
                        Recherche fiable
                    </button>

                    {isAdmin && (
                        <button
                            className={`admin-tab ${tab === 'admin' ? 'on' : ''}`}
                            onClick={() => setTab('admin')}
                        >
                            <i className="ti ti-settings" />
                            Admin / Démo
                        </button>
                    )}

                </nav>

                <div className="right">
                    {userId && <NotificationBell userId={userId} />}
                </div>
            </div>

            <section className={`hero ${tab === 'admin' ? 'admin-hero' : ''}`}>
                <div className="hero-inner">
                    <h1>{title}</h1>
                    <p>{subtitle}</p>
                </div>
            </section>

            <main className="content">

                {tab === 'reviews' && userId && (
                    <MyReviewsScreen
                        userId={userId}
                        notify={notify}
                        onReviewsChanged={() =>
                            setRefreshTick(t => t + 1)
                        }
                    />
                )}

                {tab === 'reputation' && userId && (
                    <ReputationScreen
                        key={refreshTick}
                        userId={userId}
                        notify={notify}
                    />
                )}

                {tab === 'search' && <RankedSearchScreen />}

                {tab === 'admin' && isAdmin && (
                    <AdminScreen notify={notify} />
                )}

            </main>

            <Toasts toasts={toasts} />

        </div>
    );
}
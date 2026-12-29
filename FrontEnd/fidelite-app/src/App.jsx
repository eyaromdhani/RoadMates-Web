import { useCallback, useEffect, useState } from 'react';
import { api } from './api.js';
import Account from './components/Account.jsx';
import Rewards from './components/Rewards.jsx';
import Participations from './components/Participations.jsx';
import Admin from './components/Admin.jsx';
import Wallet from './components/Wallet.jsx';
import Toasts from './components/Toasts.jsx';
import keycloak from './keycloak.js';
import RoadMatesNavbar from './components/RoadMatesNavbar.jsx';

const HERO = {
    account: [
        'Votre fidélité',
        'Gagnez des points à chaque trajet et à chaque avis, débloquez des badges et montez de niveau.'
    ],
    rewards: [
        'Récompenses',
        'Échangez vos points contre du crédit dans votre portefeuille RoadMates.'
    ],
    rides: [
        'Mes trajets',
        'Les points sont crédités automatiquement à la fin du trajet.'
    ],
    admin: [
        'Administration',
        'Gérez le catalogue des récompenses et des badges.'
    ],
};

// ==================== AUTHENTIFICATION ====================

const logout = () => keycloak.logout({
    redirectUri: window.location.origin + '/'
});

export default function App() {

    const isAdmin = keycloak.hasRealmRole('ADMIN');
    const isPassenger = keycloak.hasRealmRole('PASSAGER');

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

    if (!isAdmin && !isPassenger) {
        return (
            <div className="app">
                <RoadMatesNavbar />

                <div style={{ padding: 40, textAlign: 'center' }}>
                    <h2>Accès refusé</h2>
                    <p>Cette interface est réservée aux passagers et administrateurs.</p>
                    <button onClick={logout}>
                        Changer de compte
                    </button>
                </div>
            </div>
        );
    }

    if (!isAdmin &&
        (typeof userId !== 'string' || !userId.trim())) {

        return (
            <div style={{ padding: 40, textAlign: 'center' }}>
                <h2>Compte non configuré</h2>
                <p>L'identifiant roadmates_user_id est absent ou invalide.</p>
                <button onClick={logout}>Déconnexion</button>
            </div>
        );
    }

    return (
        <FideliteApp
            userId={isAdmin ? null : userId}
            isAdmin={isAdmin}
        />
    );
}

// ==================== INTERFACE FIDELITE ====================

function FideliteApp({ userId, isAdmin }) {

    const [tab, setTab] = useState(
        isAdmin ? 'admin' : 'account'
    );

    const [account, setAccount] = useState(undefined);
    const [accountError, setAccountError] = useState(null);
    const [history, setHistory] = useState([]);
    const [earned, setEarned] = useState([]);
    const [trust, setTrust] = useState(null);
    const [rewards, setRewards] = useState([]);
    const [badges, setBadges] = useState([]);
    const [catalogError, setCatalogError] = useState(null);
    const [toasts, setToasts] = useState([]);

    // ==================== NOTIFICATIONS ====================

    const notify = useCallback((text, tone = 'green') => {

        const id = Math.random().toString(36).slice(2);

        setToasts(t => [...t, { id, text, tone }]);

        setTimeout(() => {
            setToasts(t => t.filter(x => x.id !== id));
        }, 4500);

    }, []);

    // ==================== COMPTE FIDELITE ====================

    const loadAccount = useCallback(async () => {

        if (!userId) return;

        try {
            const a = await api.account(userId);

            const [h, b] = await Promise.all([
                api.history(userId),
                api.earnedBadges(userId)
            ]);

            setAccount(a);
            setHistory(h);
            setEarned(b);
            setAccountError(null);

        } catch (e) {

            if (e.status === 404) {
                setAccount(null);
                setHistory([]);
                setEarned([]);
                setAccountError(null);
            } else {
                setAccountError(e.message);
            }
        }

    }, [userId]);

    // ==================== CATALOGUE ====================

    const loadCatalog = useCallback(async () => {

        try {

            const [r, b] = await Promise.all([
                api.rewards(),
                api.badges()
            ]);

            setRewards(r);
            setBadges(b);
            setCatalogError(null);

        } catch (e) {
            setCatalogError(e.message);
        }

    }, []);

    // ==================== SCORE DE CONFIANCE ====================

    useEffect(() => {

        if (!userId) return;

        setAccount(undefined);
        setHistory([]);
        setEarned([]);
        setTrust(null);

        api.trustScore(userId)
            .then(setTrust)
            .catch(() => setTrust(null));

    }, [userId]);

    // ==================== RAFRAICHISSEMENT ====================

    useEffect(() => {

        if (!userId) return;

        loadAccount();

        const timer = setInterval(loadAccount, 8000);

        return () => clearInterval(timer);

    }, [userId, loadAccount]);

    useEffect(() => {
        loadCatalog();
    }, [loadCatalog]);

    const walletKey = history.filter(
        h => h.type === 'REDEMPTION'
    ).length;

    const [title, subtitle] = HERO[tab];

    return (

        <div className="app">

            {/* ==================== NAVBAR COMMUNE ==================== */}

            <RoadMatesNavbar />

            {/* ==================== NAVIGATION FIDELITE ==================== */}

            <div className="topbar">

                <nav className="tabs">

                    {!isAdmin && (
                        <>
                            <button
                                className={tab === 'account' ? 'on' : ''}
                                onClick={() => setTab('account')}
                            >
                                <i className="ti ti-award" />
                                Mon compte
                            </button>

                            <button
                                className={tab === 'rewards' ? 'on' : ''}
                                onClick={() => setTab('rewards')}
                            >
                                <i className="ti ti-gift" />
                                Récompenses
                            </button>

                            <button
                                className={tab === 'rides' ? 'on' : ''}
                                onClick={() => setTab('rides')}
                            >
                                <i className="ti ti-route" />
                                Mes trajets
                            </button>
                        </>
                    )}

                    {isAdmin && (
                        <button
                            className={tab === 'admin' ? 'on' : ''}
                            onClick={() => setTab('admin')}
                        >
                            <i className="ti ti-settings" />
                            Administration
                        </button>
                    )}

                </nav>

                <div className="right">

                    {!isAdmin && (
                        <Wallet
                            userId={userId}
                            refreshKey={walletKey}
                            notify={notify}
                        />
                    )}

                </div>

            </div>

            {/* ==================== HERO ==================== */}

            <section className="hero">
                <h1>{title}</h1>
                <p>{subtitle}</p>
            </section>

            {/* ==================== CONTENU ==================== */}

            <main className="content">

                {tab === 'account' && !isAdmin && (
                    <Account
                        userId={userId}
                        account={account}
                        error={accountError}
                        history={history}
                        earned={earned}
                        allBadges={badges}
                        trust={trust}
                        notify={notify}
                        reload={loadAccount}
                        goRewards={() => setTab('rewards')}
                    />
                )}

                {tab === 'rewards' && !isAdmin && (
                    <Rewards
                        userId={userId}
                        account={account}
                        history={history}
                        rewards={rewards}
                        error={catalogError}
                        notify={notify}
                        reload={loadAccount}
                    />
                )}

                {tab === 'rides' && !isAdmin && (
                    <Participations
                        userId={userId}
                        history={history}
                        notify={notify}
                        reload={loadAccount}
                    />
                )}

                {tab === 'admin' && isAdmin && (
                    <Admin
                        rewards={rewards}
                        badges={badges}
                        error={catalogError}
                        notify={notify}
                        reload={loadCatalog}
                    />
                )}

            </main>

            <Toasts toasts={toasts} />

        </div>
    );
}
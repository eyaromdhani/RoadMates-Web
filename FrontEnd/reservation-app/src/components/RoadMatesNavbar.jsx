import keycloak from '../keycloak.js';
import './navbar.css';

export default function RoadMatesNavbar() {

    const isAuthenticated = keycloak.authenticated;

    const username =
        keycloak.tokenParsed?.name ||
        keycloak.tokenParsed?.preferred_username ||
        'Utilisateur';

    const roles = keycloak.tokenParsed?.realm_access?.roles || [];

    const isDriver = roles.includes('CONDUCTEUR');
    const isPassenger = roles.includes('PASSAGER');
    const isAdmin = roles.includes('ADMIN');

    const links = [
        {
            name: 'Trajets',
            url: 'http://localhost:3001',
            icon: 'ti-route',
            visible: isDriver
        },
        {
            name: 'Réservation',
            url: 'http://localhost:3002',
            icon: 'ti-ticket',
            visible: isPassenger
        },
        {
            name: 'Avis',
            url: 'http://localhost:3003',
            icon: 'ti-star',
            visible: isDriver || isPassenger || isAdmin
        },
        {
            name: 'Fidélité',
            url: 'http://localhost:3004',
            icon: 'ti-gift',
            visible: isPassenger || isAdmin
        },
        {
            name: 'Incidents',
            url: 'http://localhost:3005',
            icon: 'ti-alert-triangle',
            visible: isDriver || isPassenger || isAdmin
        },
        {
            name: 'Paiement',
            url: 'http://localhost:3006',
            icon: 'ti-wallet',
            visible: isPassenger
        }
    ];

    return (
        <header className="rm-navbar">

            <div className="rm-brand">
                <i className="ti ti-car" />
                <span>Road<b>Mates</b></span>
            </div>

            <nav className="rm-links">

                {links
                    .filter(link => link.visible)
                    .map(link => (
                        <a
                            key={link.name}
                            href={link.url}
                            className={
                                window.location.origin === link.url
                                    ? 'active'
                                    : ''
                            }
                        >
                            <i className={`ti ${link.icon}`} />
                            {link.name}
                        </a>
                    ))}

            </nav>

            <div className="rm-account">

                {isAuthenticated ? (
                    <>
                        <div className="rm-user">
                            <strong>{username}</strong>

                            <small>
                                {roles
                                    .filter(role =>
                                        ['ADMIN', 'CONDUCTEUR', 'PASSAGER']
                                            .includes(role)
                                    )
                                    .join(' / ')}
                            </small>
                        </div>

                        <button
                            className="rm-logout"
                            onClick={() => keycloak.logout({
                                redirectUri:
                                    window.location.origin + '/'
                            })}
                        >
                            <i className="ti ti-logout" />
                            Déconnexion
                        </button>
                    </>
                ) : (
                    <button onClick={() => keycloak.login()}>
                        Connexion
                    </button>
                )}

            </div>

        </header>
    );
}
import keycloak from '../keycloak';
import './navbar.css';

export default function RoadMatesNavbar() {
    const name =
        keycloak.tokenParsed?.name ||
        keycloak.tokenParsed?.preferred_username ||
        'Utilisateur';

    const isDriver = keycloak.hasRealmRole('CONDUCTEUR');
    const isPassenger = keycloak.hasRealmRole('PASSAGER');
    const isAdmin = keycloak.hasRealmRole('ADMIN');

    const role = isAdmin
        ? 'ADMIN'
        : isDriver
            ? 'CONDUCTEUR'
            : isPassenger
                ? 'PASSAGER'
                : 'UTILISATEUR';

    const links = [
        {
            label: 'Trajets',
            port: 3001,
            icon: 'ti-route',
            visible: isDriver,
        },
        {
            label: 'Réservation',
            port: 3002,
            icon: 'ti-ticket',
            visible: isPassenger,
        },
        {
            label: 'Avis',
            port: 3003,
            icon: 'ti-star',
            visible: isDriver || isPassenger || isAdmin,
        },
        {
            label: 'Fidélité',
            port: 3004,
            icon: 'ti-gift',
            visible: isPassenger || isAdmin,
        },
        {
            label: 'Incidents',
            port: 3005,
            icon: 'ti-alert-triangle',
            visible: isDriver || isPassenger || isAdmin,
        },
        {
            label: 'Paiement',
            port: 3006,
            icon: 'ti-wallet',
            visible: isPassenger,
        },
    ];

    return (
        <header className="rm-navbar">
            <div className="rm-brand">
                <i className="ti ti-car" />
                <span>Road<b>Mates</b></span>
            </div>

            <nav className="rm-links">
                {links.filter(link => link.visible).map(link => (
                    <a
                        key={link.port}
                        href={`http://localhost:${link.port}/`}
                        className={
                            window.location.port === String(link.port)
                                ? 'active'
                                : ''
                        }
                    >
                        <i className={`ti ${link.icon}`} />
                        {link.label}
                    </a>
                ))}
            </nav>

            <div className="rm-account">
                <div className="rm-user">
                    <strong>{name}</strong>
                    <small>{role}</small>
                </div>

                <button
                    className="rm-logout"
                    onClick={() => keycloak.logout({
                        redirectUri: window.location.origin + '/',
                    })}
                >
                    <i className="ti ti-logout" />
                    Déconnexion
                </button>
            </div>
        </header>
    );
}
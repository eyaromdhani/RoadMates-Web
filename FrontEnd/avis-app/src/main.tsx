import { StrictMode } from 'react';
import { createRoot } from 'react-dom/client';
import App from './App.tsx';
import keycloak from './keycloak';
import './styles.css';

const root = createRoot(document.getElementById('root')!);

keycloak.init({
    onLoad: 'login-required',
    pkceMethod: 'S256',
}).then(authenticated => {
    if (authenticated) {
        root.render(
            <StrictMode>
                <App />
            </StrictMode>
        );
    }
}).catch(error => {
    console.error('Erreur Keycloak :', error);
    root.render(<p>Erreur de connexion à Keycloak</p>);
});
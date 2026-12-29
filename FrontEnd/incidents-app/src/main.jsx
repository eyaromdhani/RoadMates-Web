import React from 'react';
import { createRoot } from 'react-dom/client';
import App from './App.jsx';
import keycloak from './keycloak.js';
import './index.css';

const root = createRoot(document.getElementById('root'));

keycloak.init({
    onLoad: 'login-required',
    pkceMethod: 'S256'
}).then(authenticated => {

    if (authenticated) {
        root.render(
            <React.StrictMode>
                <App />
            </React.StrictMode>
        );
    }

}).catch(error => {
    console.error('Erreur Keycloak :', error);
    root.render(<p>Erreur de connexion à Keycloak</p>);
});
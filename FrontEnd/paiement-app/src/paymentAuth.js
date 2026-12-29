let authClient = null;

// Recevoir l'instance Keycloak de l'application active
export function configurePaymentAuth(keycloak) {
    authClient = keycloak;
}

// Récupérer un token valide pour les API Paiement
export async function getPaymentAccessToken() {

    if (!authClient || !authClient.authenticated) {
        throw new Error('Utilisateur non authentifié');
    }

    try {
        await authClient.updateToken(30);
    } catch {
        await authClient.login();
        throw new Error('Session expirée');
    }

    if (!authClient.token) {
        throw new Error('Token indisponible');
    }

    return authClient.token;
}
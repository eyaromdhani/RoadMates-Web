import Keycloak from 'keycloak-js';

const keycloak = new Keycloak({
    url: 'http://localhost:8090',
    realm: 'roadmates',
    clientId: 'roadmates-frontend',
});

export default keycloak;
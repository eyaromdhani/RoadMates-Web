const HttpError = require('./HttpError');

// Tous les appels vers les ms Spring passent par le Gateway (point d'accès unique)
const GATEWAY_URL = process.env.GATEWAY_URL || 'http://localhost:8888';
const TIMEOUT_MS = 3000;

/**
 * GET JSON vers un ms Spring.
 * - 404 -> null (ressource inexistante)
 * - injoignable / timeout / 5xx -> HttpError 503
 */
async function get(path, { service, headers = {} } = {}) {
    let res;
    try {
        res = await fetch(GATEWAY_URL + path, {
            headers: { Accept: 'application/json', ...headers },
            signal: AbortSignal.timeout(TIMEOUT_MS)
        });
    } catch (e) {
        throw new HttpError(503, `Le service ${service} est injoignable`);
    }
    if (res.status === 404) return null;
    if (!res.ok) {
        throw new HttpError(503, `Le service ${service} est indisponible (HTTP ${res.status})`);
    }
    return res.json();
}

module.exports = { get };
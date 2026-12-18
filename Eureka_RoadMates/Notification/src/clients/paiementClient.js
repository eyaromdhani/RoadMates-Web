const { get } = require('../utils/springClient');

// Paiement identifie l'utilisateur par le header X-User-Id
const getWallet = userId =>
    get('/paiement/wallets/me', { service: 'Paiement', headers: { 'X-User-Id': String(userId) } });

module.exports = { getWallet };

const { get } = require('../utils/springClient');

// compte fidélité d'un utilisateur (points + niveau)
const getAccount = userId =>
    get(`/fidelite/api/loyalty/accounts/user/${encodeURIComponent(userId)}`, { service: 'Fidelite' });

module.exports = { getAccount };

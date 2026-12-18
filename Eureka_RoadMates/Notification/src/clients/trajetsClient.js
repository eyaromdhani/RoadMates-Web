const { get } = require('../utils/springClient');

// GET /trajets/api/rides/{id} via le Gateway
const getRide = rideId =>
    get(`/trajets/api/rides/${encodeURIComponent(rideId)}`, { service: 'Trajets' });

module.exports = { getRide };
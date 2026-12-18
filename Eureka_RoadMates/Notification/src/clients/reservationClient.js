const { get } = require('../utils/springClient');

// GET /reservation/bookings/{id} via le Gateway
const getBooking = bookingId =>
    get(`/reservation/bookings/${encodeURIComponent(bookingId)}`, { service: 'Reservation' });

// toutes les réservations d'un passager
const getBookingsByPassenger = passengerId =>
    get(`/reservation/bookings/passenger/${encodeURIComponent(passengerId)}`, { service: 'Reservation' });

module.exports = { getBooking, getBookingsByPassenger };

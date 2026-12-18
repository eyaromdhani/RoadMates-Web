const repository = require('../repositories/conversationRepository');
const messageRepository = require('../repositories/messageRepository');
const HttpError = require('../utils/HttpError');
const reservationClient = require('../clients/reservationClient');
const trajetsClient = require('../clients/trajetsClient');

const CHAT_WINDOW_AFTER_DEPARTURE_HOURS = 48;
const CHAT_ALLOWED_STATUSES = ['CONFIRMEE', 'TERMINEE'];

// Fin de la messagerie : départ du trajet + 48 h
const chatDeadline = booking => {
    const departAt = booking.ride && booking.ride.departAt ? new Date(booking.ride.departAt) : null;
    return departAt
        ? new Date(departAt.getTime() + CHAT_WINDOW_AFTER_DEPARTURE_HOURS * 3600 * 1000)
        : null;
};

const findAll = () => repository.findAll();

const findById = async id => {
  const c = await repository.findById(id);
  if (!c) throw new HttpError(404, 'Conversation introuvable : ' + id);
  return c;
};

const findByBooking = async bookingId => {
  const c = await repository.findByBookingId(bookingId);
  if (!c) throw new HttpError(404, 'Aucune conversation pour la réservation : ' + bookingId);
  return c;
};

const findByUser = userId => repository.findByUser(userId);

// chat ouvert après BookingConfirmed : une seule conversation par réservation
// G1 : ouverture sécurisée d'une conversation (appels SYNCHRONES vers Reservation puis Trajets)
const create = async data => {
    const { bookingId, requesterId } = data;
    if (!bookingId || !requesterId) {
        throw new HttpError(400, 'bookingId et requesterId sont obligatoires');
    }

    // 1. Reservation : la réservation doit exister et être confirmée
    const booking = await reservationClient.getBooking(bookingId);
    if (!booking) throw new HttpError(404, 'Réservation introuvable : ' + bookingId);
    if (!CHAT_ALLOWED_STATUSES.includes(booking.status)) {
        throw new HttpError(409,
            `Messagerie disponible uniquement pour une réservation confirmée (statut : ${booking.status})`);
    }
    const deadline = chatDeadline(booking);
    if (deadline && deadline < new Date()) {
        throw new HttpError(409, `La messagerie est fermée ${CHAT_WINDOW_AFTER_DEPARTURE_HOURS} h après le trajet`);
    }
    if (!booking.ride || !booking.ride.trajetId) {
        throw new HttpError(409, 'Réservation non liée à un trajet');
    }

    // 2. Trajets : identité réelle du conducteur
    const ride = await trajetsClient.getRide(booking.ride.trajetId);
    if (!ride) throw new HttpError(404, 'Trajet introuvable : ' + booking.ride.trajetId);

    const driverId = String(ride.driverId);
    const passengerId = String(booking.passengerId);

    // 3. Seuls les participants de la réservation peuvent ouvrir la conversation
    if (String(requesterId) !== driverId && String(requesterId) !== passengerId) {
        throw new HttpError(403, "Seuls le passager et le conducteur de cette réservation peuvent ouvrir la conversation");
    }

    // 4. Une seule conversation par réservation : on renvoie l'existante
    const existing = await repository.findByBookingId(String(bookingId));
    if (existing) return { conversation: existing, created: false };

    const conversation = await repository.save({
        bookingId: String(bookingId),
        driverId,
        passengerId,
        status: 'OPEN'
    });
    return { conversation, created: true };
};

const close = async id => {
  const c = await findById(id);
  c.status = 'CLOSED';
  return c.save();
};

const remove = async id => {
  await findById(id);
  await messageRepository.deleteByConversationId(id);   // suppression des messages liés
  await repository.deleteById(id);
};

module.exports = { findAll, findById, findByBooking, findByUser, create, close, remove, chatDeadline };
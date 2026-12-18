const reservationClient = require('../clients/reservationClient');
const repository = require('../repositories/messageRepository');
const conversationService = require('./conversationService');
const HttpError = require('../utils/HttpError');

const findByConversation = async conversationId => {
  await conversationService.findById(conversationId);
  return repository.findByConversationId(conversationId);
};

const findById = async id => {
  const m = await repository.findById(id);
  if (!m) throw new HttpError(404, 'Message introuvable : ' + id);
  return m;
};

// G1 : chaque message revérifie la réservation (appel SYNCHRONE vers Reservation)
const send = async (conversationId, data) => {
    const conversation = await conversationService.findById(conversationId);
    if (conversation.status === 'CLOSED') {
        throw new HttpError(409, 'Conversation fermée');
    }
    if (!data.senderId || !data.content) {
        throw new HttpError(400, 'senderId et content sont obligatoires');
    }
    const senderId = String(data.senderId);
    if (senderId !== conversation.driverId && senderId !== conversation.passengerId) {
        throw new HttpError(403, "L'expéditeur ne fait pas partie de la conversation");
    }

    const booking = await reservationClient.getBooking(conversation.bookingId);

    // Réservation annulée / expirée / supprimée -> fermeture automatique
    if (!booking || ['ANNULEE', 'EXPIREE'].includes(booking.status)) {
        conversation.status = 'CLOSED';
        await conversation.save();
        throw new HttpError(409, 'La réservation a été annulée : la conversation est désormais fermée');
    }

    // Plus de 48 h après le trajet -> fermeture automatique
    const deadline = conversationService.chatDeadline(booking);
    if (deadline && deadline < new Date()) {
        conversation.status = 'CLOSED';
        await conversation.save();
        throw new HttpError(409, 'Le trajet est terminé depuis plus de 48 h : la conversation est fermée');
    }

    return repository.save({ conversationId, senderId, content: data.content });
};

const markAsRead = async id => {
  const m = await findById(id);
  if (!m.readAt) {
    m.readAt = new Date();
    await m.save();
  }
  return m;
};

const remove = async id => {
  await findById(id);
  await repository.deleteById(id);
};

module.exports = { findByConversation, findById, send, markAsRead, remove };

const notificationRepository = require('../repositories/notificationRepository');
const processedEventRepository = require('../repositories/processedEventRepository');
const conversationRepository = require('../repositories/conversationRepository');
const trajetsClient = require('../clients/trajetsClient');

const fmt = d => (d ? new Date(d).toLocaleString('fr-FR', { dateStyle: 'short', timeStyle: 'short' }) : '');

// Conducteur : dans l'événement (après A3) sinon demandé à Trajets
async function driverOf(e) {
    if (e.driverId) return String(e.driverId);
    if (!e.rideId) return null;
    try {
        const ride = await trajetsClient.getRide(e.rideId);
        return ride ? String(ride.driverId) : null;
    } catch {
        return null;                           // Trajets en panne : on prévient au moins le passager
    }
}

// Une réservation annulée / expirée n'a plus besoin de messagerie (lien avec G1)
async function closeConversation(reservationId) {
    const c = await conversationRepository.findByBookingId(String(reservationId));
    if (c && c.status === 'OPEN') {
        c.status = 'CLOSED';
        await c.save();
    }
}

// Règles métier : qui prévenir, avec quel message, pour chaque événement
async function buildNotifications(key, e) {
    const passenger = String(e.passengerId);
    const ref = String(e.reservationId);
    const seats = `${e.seats} place(s)`;
    const list = [];
    const add = (userId, type, title, content) => {
        if (userId) list.push({ userId, type, title, content, refId: ref });
    };

    switch (key) {
        case 'booking.confirmed':
            add(passenger, 'BOOKING_CONFIRMED', 'Réservation confirmée',
                (e.reason ? `${e.reason}. ` : '') + `Vos ${seats} sur le trajet #${e.rideId} sont garanties.`);
            add(await driverOf(e), 'BOOKING_CONFIRMED', 'Nouveau passager',
                `La réservation #${ref} est payée : ${seats} réservée(s) sur votre trajet #${e.rideId}.`);
            break;

        case 'booking.expired':
            add(passenger, 'BOOKING_EXPIRED', 'Réservation expirée',
                `Votre réservation #${ref} n'a pas été payée à temps : vos ${seats} ont été libérées.`);
            await closeConversation(ref);
            break;

        case 'booking.promoted':
            add(passenger, 'BOOKING_PROMOTED', "Une place s'est libérée !",
                `Vous sortez de la liste d'attente (réservation #${ref}). Payez avant ${fmt(e.expiresAt)} pour garder vos ${seats}.`);
            break;

        case 'booking.cancelled': {
            add(passenger, 'BOOKING_CANCELLED', 'Réservation annulée', e.reason || `Votre réservation #${ref} est annulée.`);
            // le conducteur n'est prévenu que si c'est le passager qui annule
            if ((e.reason || '').startsWith('Annulée par le passager')) {
                add(await driverOf(e), 'BOOKING_CANCELLED', 'Un passager a annulé',
                    `La réservation #${ref} est annulée : ${seats} à nouveau disponible(s) sur votre trajet #${e.rideId}.`);
            }
            await closeConversation(ref);
            break;
        }

        case 'booking.reconfirmation-required':
            add(passenger, 'BOOKING_RECONFIRMATION_REQUIRED', 'Action requise : horaire modifié', e.reason);
            break;

        case 'booking.reconfirmed':
            add(await driverOf(e), 'BOOKING_RECONFIRMED', 'Passager reconfirmé',
                `Le passager de la réservation #${ref} accepte le nouvel horaire (${seats}).`);
            break;

        case 'booking.completed':
            add(passenger, 'BOOKING_COMPLETED', "Merci d'avoir voyagé !",
                `Trajet #${e.rideId} terminé : notez votre conducteur sous 7 jours.`);
            add(await driverOf(e), 'BOOKING_COMPLETED', 'Trajet terminé',
                `Notez votre passager (réservation #${ref}) sous 7 jours.`);
            break;

        case 'booking.waitlist-closed':
            add(passenger, 'BOOKING_WAITLIST_CLOSED', "Liste d'attente close",
                `Le trajet #${e.rideId} est parti sans qu'une place se libère. Aucun montant n'a été débité.`);
            break;

        default:
            break;                               // événement non concerné
    }
    return list;
}

// Point d'entrée appelé pour chaque message RabbitMQ
module.exports = async function handleBookingEvent(key, e) {
    // Idempotence : un événement déjà traité est ignoré
    if (e.eventId && await processedEventRepository.findByEventId(e.eventId)) {
        console.log(`G3 : [${key}] ${e.eventId} déjà traité, ignoré`);
        return;
    }
    const notifications = await buildNotifications(key, e);
    for (const n of notifications) {
        await notificationRepository.save(n);
    }
    if (e.eventId) {
        await processedEventRepository.save({ eventId: e.eventId, type: key });
    }
    console.log(`G3 : [${key}] réservation #${e.reservationId} -> ${notifications.length} notification(s)`);
};
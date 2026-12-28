const notificationRepository = require('../repositories/notificationRepository');
const processedEventRepository = require('../repositories/processedEventRepository');
const conversationRepository = require('../repositories/conversationRepository');
const trajetsClient = require('../clients/trajetsClient');

const fmt = d => (d ? new Date(d).toLocaleString('fr-FR', { dateStyle: 'short', timeStyle: 'short' }) : '');

async function driverOf(e) {
    if (e.driverId) return String(e.driverId);
    if (!e.rideId) return null;

    try {
        const ride = await trajetsClient.getRide(e.rideId);
        return ride ? String(ride.driverId) : null;
    } catch {
        return null;
    }
}

async function closeConversation(reservationId) {
    const c = await conversationRepository.findByBookingId(String(reservationId));
    if (c && c.status === 'OPEN') {
        c.status = 'CLOSED';
        await c.save();
    }
}

async function buildNotifications(key, e) {
    if (key === 'sos.triggered') {
        if (!e.tripId) {
            console.warn(`SOS ${e.alertId || '(sans id)'} sans trajet : aucune notification créée`);
            return [];
        }

        if (!e.alertId) {
            throw new Error('Événement SOS sans alertId');
        }

        const ride = await trajetsClient.getRide(e.tripId);
        if (!ride || !ride.driverId) {
            throw new Error(`Conducteur introuvable pour le trajet ${e.tripId}`);
        }

        return [{
            userId: String(ride.driverId),
            type: 'SOS_TRIGGERED',
            title: 'Alerte SOS sur votre trajet',
            content:
                `SOS déclenché par l'utilisateur ${e.userId}. ` +
                `Position : ${e.latitude}, ${e.longitude}. ` +
                `Message : ${e.message || 'Aucun détail fourni.'}`,
            refId: String(e.alertId)
        }];
    }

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
            add(passenger, 'BOOKING_CANCELLED', 'Réservation annulée',
                e.reason || `Votre réservation #${ref} est annulée.`);

            if ((e.reason || '').startsWith('Annulée par le passager')) {
                add(await driverOf(e), 'BOOKING_CANCELLED', 'Un passager a annulé',
                    `La réservation #${ref} est annulée : ${seats} à nouveau disponible(s) sur votre trajet #${e.rideId}.`);
            }

            await closeConversation(ref);
            break;
        }

        case 'booking.reconfirmation-required':
            add(passenger, 'BOOKING_RECONFIRMATION_REQUIRED',
                'Action requise : horaire modifié', e.reason);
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
            break;
    }

    return list;
}

module.exports = async function handleBookingEvent(key, e) {
    if (key === 'sos.triggered' && !e.eventId) {
        throw new Error('Événement SOS sans eventId');
    }

    if (e.eventId && await processedEventRepository.findByEventId(e.eventId)) {
        console.log(`Événement [${key}] ${e.eventId} déjà traité, ignoré`);
        return;
    }

    const notifications = await buildNotifications(key, e);

    for (const notification of notifications) {
        await notificationRepository.save(notification);
    }

    if (e.eventId) {
        await processedEventRepository.save({ eventId: e.eventId, type: key });
    }

    console.log(
        `Événement [${key}] ${e.eventId || ''} -> ${notifications.length} notification(s)`
    );
};
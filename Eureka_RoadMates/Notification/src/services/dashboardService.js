const notificationRepository = require('../repositories/notificationRepository');
const reservationClient = require('../clients/reservationClient');
const paiementClient = require('../clients/paiementClient');
const fideliteClient = require('../clients/fideliteClient');

const round2 = n => Math.round(n * 100) / 100;

// Résultat d'une source : { ok, data } ou { ok:false, error }
const settle = r => (r.status === 'fulfilled'
    ? { ok: true, data: r.value }
    : { ok: false, error: r.reason && r.reason.message ? r.reason.message : 'indisponible' });

// G2 : appels SYNCHRONES en parallèle vers 3 ms Spring + MongoDB
const build = async userId => {
    const now = new Date();

    const [bookingsR, walletR, loyaltyR, unreadR] = await Promise.allSettled([
        reservationClient.getBookingsByPassenger(userId),
        paiementClient.getWallet(userId),
        fideliteClient.getAccount(userId),
        notificationRepository.findUnreadByUserId(String(userId))
    ]);
    const bookings = settle(bookingsR);
    const wallet = settle(walletR);
    const loyalty = settle(loyaltyR);
    const unread = settle(unreadR);

    const balance = wallet.ok && wallet.data ? Number(wallet.data.balance) : null;

    // ---------- Analyse des réservations ----------
    let trips = null;
    let stats = null;
    const alerts = [];

    if (bookings.ok) {
        const list = bookings.data || [];
        const departOf = b => (b.ride && b.ride.departAt ? new Date(b.ride.departAt) : null);
        const view = b => ({
            reservationId: b.id,
            rideId: b.ride ? b.ride.trajetId : null,
            route: b.ride ? `${b.ride.departure} -> ${b.ride.arrival}` : null,
            departAt: b.ride ? b.ride.departAt : null,
            seats: b.seats,
            status: b.status
        });

        const upcoming = list
            .filter(b => b.status === 'CONFIRMEE' && departOf(b) && departOf(b) > now)
            .sort((a, b) => departOf(a) - departOf(b));

        const pending = list
            .filter(b => b.status === 'EN_ATTENTE' && b.expiresAt && new Date(b.expiresAt) > now)
            .map(b => {
                const due = round2((b.unitPrice || (b.ride ? b.ride.price : 0)) * b.seats);
                const minutesLeft = Math.max(0, Math.ceil((new Date(b.expiresAt) - now) / 60000));
                // alerte métier : le portefeuille ne couvre pas le paiement
                if (balance !== null && balance < due) {
                    alerts.push({
                        type: 'SOLDE_INSUFFISANT',
                        reservationId: b.id,
                        message: `Rechargez ${round2(due - balance)} DT avant ${minutesLeft} min pour confirmer la réservation #${b.id}`
                    });
                }
                if (balance === null && wallet.ok) {
                    alerts.push({ type: 'PAS_DE_PORTEFEUILLE', reservationId: b.id,
                        message: `Créez un portefeuille pour payer la réservation #${b.id}` });
                }
                return { ...view(b), amountDue: due, minutesLeft };
            });

        const toReconfirm = list.filter(b => b.status === 'CONFIRMEE' && b.reconfirmationRequired === true);
        toReconfirm.forEach(b => alerts.push({
            type: 'RECONFIRMATION',
            reservationId: b.id,
            message: `Le conducteur a changé l'horaire : reconfirmez ou annulez sans frais avant ${b.reconfirmDeadline}`
        }));

        const waitlist = list.filter(b => b.status === 'LISTE_ATTENTE');

        const paid = list.reduce((s, b) => s + (b.amountPaid || 0), 0);
        const refunded = list.reduce((s, b) => s + (b.amountRefunded || 0), 0);

        trips = {
            upcoming: upcoming.map(view),
            pendingPayment: pending,
            waitlist: waitlist.map(view),
            reconfirmationRequired: toReconfirm.map(view)
        };
        stats = {
            tripsCompleted: list.filter(b => b.status === 'TERMINEE').length,
            totalSpent: round2(paid - refunded),
            lateCancellations: list.filter(b => b.lateCancellation === true).length
        };
    }

    // ---------- Notifications ----------
    const notifications = unread.ok
        ? { unreadCount: unread.data.length, latest: unread.data.slice(0, 5) }
        : null;

    return {
        userId: String(userId),
        generatedAt: now.toISOString(),
        trips,
        stats,
        wallet: wallet.ok
            ? (wallet.data ? { balance, currency: wallet.data.currency } : { balance: 0, message: 'Aucun portefeuille' })
            : null,
        loyalty: loyalty.ok && loyalty.data
            ? { points: loyalty.data.pointsBalance, level: loyalty.data.level }
            : null,
        notifications,
        alerts,
        // état de chaque source : le tableau de bord reste utilisable même si un ms est en panne
        sources: {
            reservation: bookings.ok ? 'OK' : bookings.error,
            paiement: wallet.ok ? 'OK' : wallet.error,
            fidelite: loyalty.ok ? 'OK' : loyalty.error,
            notifications: unread.ok ? 'OK' : unread.error
        },
        partial: ![bookings, wallet, loyalty, unread].every(s => s.ok)
    };
};

module.exports = { build };
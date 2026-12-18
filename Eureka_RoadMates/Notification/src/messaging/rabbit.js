const amqp = require('amqplib');

const RABBIT_URL = process.env.RABBIT_URL || 'amqp://guest:guest@localhost:5672';
const EXCHANGE = 'roadmates.events';
const QUEUE = 'notification.booking-events';
const DLQ = 'notification.booking-events.dlq';
const RETRY_MS = 5000;

// Consommateur des événements booking.* (reconnexion automatique si RabbitMQ tombe)
async function startBookingConsumer(handler) {
    try {
        const conn = await amqp.connect(RABBIT_URL);
        conn.on('error', err => console.error('RabbitMQ :', err.message));
        conn.on('close', () => {
            console.warn('RabbitMQ déconnecté, nouvelle tentative dans 5 s');
            setTimeout(() => startBookingConsumer(handler), RETRY_MS);
        });

        const ch = await conn.createChannel();
        await ch.assertExchange(EXCHANGE, 'topic', { durable: true });
        await ch.assertQueue(DLQ, { durable: true });
        await ch.assertQueue(QUEUE, { durable: true, deadLetterExchange: '', deadLetterRoutingKey: DLQ });
        await ch.bindQueue(QUEUE, EXCHANGE, 'booking.#');
        ch.prefetch(10);

        await ch.consume(QUEUE, async msg => {
            if (!msg) return;
            const key = msg.fields.routingKey;
            try {
                const event = JSON.parse(msg.content.toString());
                await handler(key, event);
                ch.ack(msg);                       // traité : retiré de la file
            } catch (e) {
                console.error(`G3 : échec [${key}] -> DLQ :`, e.message);
                ch.nack(msg, false, false);        // rangé dans la DLQ
            }
        });
        console.log(`G3 : écoute de la file ${QUEUE} (booking.#)`);
    } catch (e) {
        // e.message est vide pour une AggregateError (ex. ECONNREFUSED sur ::1 et 127.0.0.1)
        const reason = e.message || e.code || (e.errors && e.errors[0] && e.errors[0].code) || String(e);
        console.warn(`RabbitMQ indisponible (${reason}), nouvelle tentative dans 5 s`);
        setTimeout(() => startBookingConsumer(handler), RETRY_MS);
    }
}

module.exports = { startBookingConsumer };
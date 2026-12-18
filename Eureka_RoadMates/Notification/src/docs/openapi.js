// Documentation OpenAPI du MS Notification (servie sur /v3/api-docs)
const NOTIFICATION_TYPES = require('../models/NotificationType');

const id = (name, desc = '') => ({ name, in: 'path', required: true, schema: { type: 'string' }, description: desc });
const ok = (schema, code = '200', description = 'OK') => ({
    [code]: { description, content: { 'application/json': { schema } } },
});
const ref = (n) => ({ $ref: `#/components/schemas/${n}` });
const list = (n) => ({ type: 'array', items: ref(n) });
const body = (n) => ({ required: true, content: { 'application/json': { schema: ref(n) } } });
const noContent = { 204: { description: 'No Content' } };

module.exports = {
    openapi: '3.0.3',
    info: { title: 'Microservice Notification', version: '1.0.0', description: 'Node.js / Express / MongoDB' },
    // URL relative : Swagger UI appellera http://localhost:8888/notification/... (via le gateway)
    servers: [{ url: '/notification', description: 'Via Gateway' }],
    tags: [
        { name: 'notification-controller' },
        { name: 'conversation-controller' },
        { name: 'message-controller' },
        { name: 'processed-event-controller' },
    ],
    paths: {
        // ---------- Notifications ----------
        '/api/notifications': {
            get: { tags: ['notification-controller'], summary: 'Lister les notifications', responses: ok(list('Notification')) },
            post: {
                tags: ['notification-controller'], summary: 'Créer une notification',
                parameters: [{ name: 'eventId', in: 'query', required: false, schema: { type: 'string' }, description: 'Idempotence' }],
                requestBody: body('NotificationInput'),
                responses: ok(ref('Notification'), '201', 'Created'),
            },
        },
        '/api/notifications/user/{userId}': {
            get: { tags: ['notification-controller'], parameters: [id('userId')], responses: ok(list('Notification')) },
        },
        '/api/notifications/user/{userId}/unread': {
            get: { tags: ['notification-controller'], parameters: [id('userId')], responses: ok(list('Notification')) },
        },
        '/api/notifications/{id}': {
            get: { tags: ['notification-controller'], parameters: [id('id')], responses: ok(ref('Notification')) },
            delete: { tags: ['notification-controller'], parameters: [id('id')], responses: noContent },
        },
        '/api/notifications/{id}/read': {
            patch: { tags: ['notification-controller'], parameters: [id('id')], responses: ok(ref('Notification')) },
        },

        // ---------- Conversations ----------
        '/api/notifications/conversations': {
            get: { tags: ['conversation-controller'], responses: ok(list('Conversation')) },
            post: { tags: ['conversation-controller'], requestBody: body('ConversationInput'), responses: ok(ref('Conversation'), '201', 'Created') },
        },
        '/api/notifications/conversations/booking/{bookingId}': {
            get: { tags: ['conversation-controller'], parameters: [id('bookingId')], responses: ok(list('Conversation')) },
        },
        '/api/notifications/conversations/user/{userId}': {
            get: { tags: ['conversation-controller'], parameters: [id('userId')], responses: ok(list('Conversation')) },
        },
        '/api/notifications/conversations/{id}': {
            get: { tags: ['conversation-controller'], parameters: [id('id')], responses: ok(ref('Conversation')) },
            delete: { tags: ['conversation-controller'], parameters: [id('id')], responses: noContent },
        },
        '/api/notifications/conversations/{id}/close': {
            patch: { tags: ['conversation-controller'], parameters: [id('id')], responses: ok(ref('Conversation')) },
        },
        '/api/notifications/conversations/{id}/messages': {
            get: { tags: ['conversation-controller'], parameters: [id('id')], responses: ok(list('Message')) },
            post: { tags: ['conversation-controller'], parameters: [id('id')], requestBody: body('MessageInput'), responses: ok(ref('Message'), '201', 'Created') },
        },

        // ---------- Messages ----------
        '/api/notifications/messages/{id}': {
            get: { tags: ['message-controller'], parameters: [id('id')], responses: ok(ref('Message')) },
            delete: { tags: ['message-controller'], parameters: [id('id')], responses: noContent },
        },
        '/api/notifications/messages/{id}/read': {
            patch: { tags: ['message-controller'], parameters: [id('id')], responses: ok(ref('Message')) },
        },

        // ---------- Processed events ----------
        '/api/notifications/events': {
            get: { tags: ['processed-event-controller'], responses: ok(list('ProcessedEvent')) },
            post: { tags: ['processed-event-controller'], requestBody: body('ProcessedEventInput'), responses: ok(ref('ProcessedEvent'), '201', 'Created') },
        },
        '/api/notifications/events/{eventId}': {
            get: { tags: ['processed-event-controller'], parameters: [id('eventId')], responses: ok(ref('ProcessedEvent')) },
            delete: { tags: ['processed-event-controller'], parameters: [id('eventId')], responses: noContent },
        },
        '/api/notifications/user/{userId}/dashboard': {
            get: {
                tags: ['notification-controller'],
                summary: 'Tableau de bord agrégé (Reservation + Paiement + Fidélité + notifications)',
                parameters: [id('userId')],
                responses: {
                    200: { description: 'Toutes les sources ont répondu' },
                    206: { description: 'Réponse partielle : au moins un microservice indisponible' },
                },
            },
        },
    },
    components: {
        schemas: {
            NotificationInput: {
                type: 'object', required: ['userId', 'type', 'title'],
                properties: {
                    userId: { type: 'string' },
                    type: { type: 'string', enum: [...NOTIFICATION_TYPES] },
                    title: { type: 'string' },
                    content: { type: 'string' },
                    refId: { type: 'string' },
                },
            },
            Notification: {
                allOf: [ref('NotificationInput'), {
                    type: 'object',
                    properties: { id: { type: 'string' }, read: { type: 'boolean' }, createdAt: { type: 'string', format: 'date-time' } },
                }],
            },
            ConversationInput: {
                type: 'object', required: ['bookingId', 'requesterId'],
                properties: {
                    bookingId: { type: 'string', description: 'id de la réservation (ms Reservation)' },
                    requesterId: { type: 'string', description: 'passager ou conducteur qui ouvre la conversation' },
                },
            },
            Conversation: {
                type: 'object',
                properties: {
                    id: { type: 'string' }, bookingId: { type: 'string' }, driverId: { type: 'string' },
                    passengerId: { type: 'string' }, status: { type: 'string', enum: ['OPEN', 'CLOSED'] },
                    createdAt: { type: 'string', format: 'date-time' },
                },
            },
            MessageInput: {
                type: 'object', required: ['senderId', 'content'],
                properties: { senderId: { type: 'string' }, content: { type: 'string' } },
            },
            Message: {
                allOf: [ref('MessageInput'), {
                    type: 'object',
                    properties: {
                        id: { type: 'string' }, conversationId: { type: 'string' },
                        sentAt: { type: 'string', format: 'date-time' }, readAt: { type: 'string', format: 'date-time', nullable: true },
                    },
                }],
            },
            ProcessedEventInput: {
                type: 'object', required: ['eventId'],
                properties: { eventId: { type: 'string' }, type: { type: 'string' } },
            },
            ProcessedEvent: {
                allOf: [ref('ProcessedEventInput'), {
                    type: 'object',
                    properties: { id: { type: 'string' }, processedAt: { type: 'string', format: 'date-time' } },
                }],
            },
        },
    },
};
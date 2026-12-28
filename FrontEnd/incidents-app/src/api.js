const BASE = '/api'

async function request(path, options = {}) {
    const headers = {}
    if (options.body !== undefined) headers['Content-Type'] = 'application/json'

    let response
    try {
        response = await fetch(`${BASE}${path}`, {
            method: options.method || 'GET',
            headers,
            body: options.body === undefined ? undefined : JSON.stringify(options.body),
        })
    } catch {
        throw new Error('Serveur inaccessible. Vérifie que le Gateway est démarré.')
    }

    const text = await response.text()
    let data = null
    try {
        data = text ? JSON.parse(text) : null
    } catch {
        data = text
    }

    if (!response.ok) {
        throw new Error(data?.message || data?.error || `Erreur ${response.status}`)
    }
    return data
}

export const api = {
    createSos: (alert) => request('/incidents/sos', { method: 'POST', body: alert }),
    ride: (id) => request(`/trajets/api/rides/${encodeURIComponent(id)}`),
    notifications: (userId) =>
        request(`/notification/api/notifications/user/${encodeURIComponent(userId)}`),
    reportIncident: (incident) =>
        request('/incidents/incidents/report', { method: 'POST', body: incident }),
    incidents: () => request('/incidents/incidents'),
    priority: (id) => request(`/incidents/incidents/${encodeURIComponent(id)}/priority`),
}
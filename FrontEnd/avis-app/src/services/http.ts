import keycloak from '../keycloak';
const BASE_URL = (import.meta.env.VITE_API_BASE_URL || '/api/avis').replace(/\/$/, '');

export class ApiError extends Error {
  readonly status: number;
  readonly details?: unknown;

  constructor(status: number, message: string, details?: unknown) {
    super(message);
    this.name = 'ApiError';
    this.status = status;
    this.details = details;
  }
}

export interface RequestOptions {
  params?: Record<string, string | number | boolean | undefined | null>;
  body?: unknown;
  userId?: string;
}

export async function request<T>(
  method: 'GET' | 'POST' | 'PUT' | 'PATCH' | 'DELETE',
  path: string,
  options: RequestOptions = {},
): Promise<T> {
  const { params, body, userId } = options;
  const url = new URL(`${BASE_URL}${path}`, window.location.origin);

  if (params) {
    Object.entries(params).forEach(([key, value]) => {
      if (value !== undefined && value !== null && value !== '') {
        url.searchParams.set(key, String(value));
      }
    });
  }

    if (!keycloak.authenticated) {
        throw new ApiError(401, 'Utilisateur non authentifié');
    }

    try {
        await keycloak.updateToken(30);
    } catch {
        await keycloak.login();
        throw new ApiError(401, 'Session expirée');
    }

    if (!keycloak.token) {
        throw new ApiError(401, 'Token absent');
    }

    const headers: Record<string, string> = {
        Authorization: `Bearer ${keycloak.token}`,
        Accept: 'application/json',
    };
  if (body !== undefined) {
    headers['Content-Type'] = 'application/json';
  }
  if (userId) {
    headers['X-User-Id'] = userId;
  }

  let response: Response;
  try {
    response = await fetch(`${url.pathname}${url.search}`, {
      method,
      headers,
      body: body !== undefined ? JSON.stringify(body) : undefined,
    });
  } catch {
    throw new ApiError(0, 'Serveur Avis injoignable. Vérifiez que le Gateway (8888) et le microservice Avis sont démarrés.');
  }

  const rawText = await response.text();
  let data: unknown = null;
  if (rawText) {
    try {
      data = JSON.parse(rawText);
    } catch {
      data = rawText;
    }
  }

  if (!response.ok) {
    const obj = typeof data === 'object' && data !== null ? (data as Record<string, unknown>) : null;
    const message =
      (obj && typeof obj.message === 'string' && obj.message) ||
      (obj && typeof obj.error === 'string' && obj.error) ||
      (typeof data === 'string' && data) ||
      `Erreur HTTP ${response.status}`;
    throw new ApiError(response.status, message, data);
  }

  return data as T;
}

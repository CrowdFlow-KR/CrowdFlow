// HTTP access to the backend. Errors follow RFC 7807 (Spring ProblemDetail) and become ApiError.

export class ApiError extends Error {
  constructor(
    readonly status: number,
    message: string,
  ) {
    super(message);
    this.name = 'ApiError';
  }

  get isUnauthorized(): boolean {
    return this.status === 401;
  }
}

export type Fetch = (input: string, init?: RequestInit) => Promise<Response>;

/** Gives the current access token and, when it is rejected, tries to get a new one once. */
export interface AccessTokenSource {
  accessToken(): string | null;
  refreshAccessToken(): Promise<boolean>;
}

export interface RequestOptions {
  method?: 'GET' | 'POST' | 'PATCH' | 'DELETE';
  body?: unknown;
  /** Public endpoints (login, refresh, logout) do not send a token. */
  auth?: boolean;
}

export class HttpClient {
  private tokens: AccessTokenSource | null = null;

  constructor(
    private readonly baseUrl: string,
    private readonly fetchFn: Fetch,
  ) {}

  useTokens(source: AccessTokenSource): void {
    this.tokens = source;
  }

  async request<T>(path: string, options: RequestOptions = {}): Promise<T> {
    const auth = options.auth ?? true;
    let response = await this.send(path, options, auth);
    // The access token lives 15 minutes: on a 401, renew the session once and repeat the call.
    if (response.status === 401 && auth && this.tokens && (await this.tokens.refreshAccessToken())) {
      response = await this.send(path, options, auth);
    }
    if (!response.ok) {
      throw new ApiError(response.status, await errorMessage(response));
    }
    if (response.status === 204) {
      return undefined as T;
    }
    const text = await response.text();
    return (text ? JSON.parse(text) : undefined) as T;
  }

  private send(path: string, options: RequestOptions, auth: boolean): Promise<Response> {
    const headers: Record<string, string> = { Accept: 'application/json' };
    if (options.body !== undefined) headers['Content-Type'] = 'application/json';
    const token = auth ? this.tokens?.accessToken() : null;
    if (token) headers.Authorization = `Bearer ${token}`;
    return this.fetchFn(`${this.baseUrl.replace(/\/$/, '')}${path}`, {
      method: options.method ?? 'GET',
      headers,
      body: options.body === undefined ? undefined : JSON.stringify(options.body),
    }).catch((cause: unknown) => {
      throw new ApiError(0, `The server cannot be reached (${String(cause)})`);
    });
  }
}

async function errorMessage(response: Response): Promise<string> {
  try {
    const problem = (await response.json()) as { detail?: string; title?: string };
    if (problem.detail) return problem.detail;
    if (problem.title) return problem.title;
  } catch {
    // Not JSON: fall back to the status text.
  }
  return response.statusText || `Request failed with status ${response.status}`;
}

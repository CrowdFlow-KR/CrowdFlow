import type { Fetch } from '../src/model/http';

export interface Call {
  method: string;
  url: string;
  body: unknown;
  authorization: string | null;
}

type Handler = (call: Call) => { status: number; body?: unknown } | Promise<{ status: number; body?: unknown }>;

/** A scripted backend: routes are "METHOD /path" and can be replaced during a test. */
export class FakeFetch {
  readonly calls: Call[] = [];
  private routes = new Map<string, Handler>();

  on(route: string, handler: Handler | { status: number; body?: unknown }): this {
    this.routes.set(route, typeof handler === 'function' ? handler : () => handler);
    return this;
  }

  readonly fetch: Fetch = async (input, init) => {
    const url = new URL(input);
    const headers = (init?.headers ?? {}) as Record<string, string>;
    const call: Call = {
      method: init?.method ?? 'GET',
      url: input,
      body: init?.body ? JSON.parse(String(init.body)) : undefined,
      authorization: headers.Authorization ?? null,
    };
    this.calls.push(call);
    const handler = this.routes.get(`${call.method} ${url.pathname}`);
    if (!handler) return json(404, { title: 'Not Found', detail: `No route ${call.method} ${url.pathname}` });
    const { status, body } = await handler(call);
    return json(status, body);
  };

  callsTo(route: string): Call[] {
    const [method, path] = route.split(' ');
    return this.calls.filter((call) => call.method === method && new URL(call.url).pathname === path);
  }
}

function json(status: number, body: unknown): Response {
  if (status === 204 || body === undefined) return new Response(null, { status });
  return new Response(JSON.stringify(body), { status, headers: { 'Content-Type': 'application/json' } });
}

export function tokens(n: number) {
  return { accessToken: `access-${n}`, tokenType: 'Bearer', expiresIn: 900, refreshToken: `refresh-${n}`, refreshExpiresIn: 604800 };
}

export const admin = { id: 'u-1', email: 'admin@crowdflow.dev', name: 'Admin', roles: ['SUPER_ADMIN'] };

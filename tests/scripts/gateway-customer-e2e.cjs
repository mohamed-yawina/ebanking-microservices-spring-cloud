const crypto = require('node:crypto');

const destinations = [
    { name: 'Gateway', url: 'http://localhost:8080' },
    { name: 'Customer direct', url: 'http://localhost:8081' }
];
const knownIds = [1, 2, 3];
const origin = 'http://localhost:4200';
const forged = { 'X-User-Id': '2', 'X-User-Sub': 'synthetic-sub', 'X-Roles': 'ADVISOR', 'X-Forwarded-User': 'advisor1' };
const jwtPattern = /eyJ[A-Za-z0-9_-]{8,}\.[A-Za-z0-9_-]{8,}\.[A-Za-z0-9_-]{8,}/;

function profile(value, id) {
    return value && value.id === id && typeof value.name === 'string' && typeof value.email === 'string'
        && !Object.hasOwn(value, 'keycloakSubject') && !Object.hasOwn(value, 'sub');
}

function safeDenial(text, status) {
    if (!text.trim() || text.trim() === 'Invalid CORS request') return true;
    try {
        const obj = JSON.parse(text);
        const fields = new Set(['timestamp', 'status', 'error', 'path', 'message', 'title', 'detail', 'type', 'instance']);
        return obj && !Array.isArray(obj) && obj.status === status
            && Object.keys(obj).every(key => fields.has(key))
            && ['message', 'detail', 'title', 'error'].every(key => obj[key] === undefined ||
                /^(|Unauthorized|Forbidden|Access Denied|Access denied|Customer access denied|Bank account access denied|No message available|Invalid CORS request)$/i.test(obj[key]));
    } catch (_) { return false; }
}

class HttpCampaign {
    constructor(record, fetchLocal) {
        this.record = record;
        this.fetchLocal = fetchLocal;
        this.tokens = new Set();
    }

    block(scope, label, expected, reason) {
        this.record(scope, label, 'BLOCKED', 'Attendu HTTP ' + expected + ' ; ' + reason);
    }

    async request(destination, scope, method, path, expected, options = {}) {
        const label = method + ' ' + (options.label || path);
        const user = options.user;
        if (options.requiresUser && !user) {
            this.block(scope, label, expected, 'JWT validé requis');
            return null;
        }
        if (user && !options.expired && user.claims.exp * 1000 <= Date.now() + 10000) {
            this.block(scope, label, expected, 'JWT expiré ou trop proche de son expiration');
            return null;
        }
        if (user) this.tokens.add(user.token);
        const token = options.token ?? user?.token;
        try {
            const headers = { ...options.headers };
            if (token) headers.Authorization = 'Bearer ' + token;
            if (options.body) headers['Content-Type'] = 'application/json';
            const response = await this.fetchLocal(destination.url + path, {
                method, headers, ...(options.body ? { body: JSON.stringify(options.body) } : {})
            });
            const text = await response.text();
            const headerText = [...response.headers.values()].join('\n');
            const sensitive = jwtPattern.test(text) || jwtPattern.test(headerText) ||
                [...this.tokens].some(t => text.includes(t) || headerText.includes(t));
            let data;
            try { data = text ? JSON.parse(text) : undefined; } catch (_) {}
            const denialSafe = ![401, 403].includes(response.status) || safeDenial(text, response.status);
            const valid = response.status === expected && !sensitive && denialSafe
                && (options.validate ? options.validate(data, response, text) : true);
            const detail = 'Attendu HTTP ' + expected + ' ; observé HTTP ' + response.status
                + (sensitive ? ' ; jeton détecté (masqué)' : !denialSafe ? ' ; contenu de refus inhabituel (masqué)'
                    : !valid && response.status === expected ? ' ; contenu/en-têtes non conformes' : '');
            this.record(scope, label, valid ? 'PASS' : 'FAIL', detail);
            return { valid, status: response.status, data };
        } catch (_) {
            this.record(scope, label, 'FAIL', 'Attendu HTTP ' + expected + ' ; requête échouée');
            return null;
        }
    }

}

class GatewayCustomerCampaign extends HttpCampaign {
    constructor(record, fetchLocal) {
        super(record, fetchLocal);
        this.marker = 'e2e496-' + crypto.randomUUID();
        this.fixtures = new Map();
        this.temporaryIds = new Set();
        this.attemptedCreation = false;
        this.originalProfiles = null;
    }

    payload(label, subject) {
        const body = { name: this.marker + '-' + label, email: this.marker + '-' + label + '@example.invalid' };
        if (subject !== undefined) body.keycloakSubject = subject;
        return body;
    }

    isTemporary(customer) {
        return customer && Number.isSafeInteger(customer.id) && customer.id > 3
            && typeof customer.name === 'string' && typeof customer.email === 'string'
            && customer.name.startsWith(this.marker + '-') && customer.email.startsWith(this.marker + '-')
            && customer.email.endsWith('@example.invalid');
    }

    async publicChecks() {
        for (const destination of destinations) {
            const scope = destination.name + ' / anonyme';
            await this.request(destination, scope, 'GET', '/actuator/health', 200,
                { validate: data => data?.status === 'UP' && !data.details && !data.components });
            for (const endpoint of ['/customers', '/customers/me', '/customers/1']) {
                await this.request(destination, scope, 'GET', endpoint, 401);
                await this.request(destination, scope, 'GET', endpoint, 401,
                    { token: 'invalid-token', label: endpoint + ' (JWT invalide)' });
            }
            await this.request(destination, scope, 'GET', '/customers/2', 401,
                { headers: forged, label: '/customers/2 (identité falsifiée sans JWT)' });
        }
        const gateway = destinations[0];
        const preflight = { Origin: origin, 'Access-Control-Request-Method': 'PUT',
            'Access-Control-Request-Headers': 'authorization, content-type' };
        await this.request(gateway, 'Gateway / CORS', 'OPTIONS', '/customers/1', 200, { headers: preflight,
            validate: (_, r) => r.headers.get('access-control-allow-origin') === origin
                && /\bPUT\b/i.test(r.headers.get('access-control-allow-methods') || '')
                && /\bauthorization\b/i.test(r.headers.get('access-control-allow-headers') || '')
                && /\bcontent-type\b/i.test(r.headers.get('access-control-allow-headers') || '') });
        for (const [endpoint, headers, reason] of [
            ['/customers/1', { ...preflight, Origin: 'http://untrusted.example' }, 'origine étrangère'],
            ['/customers/1', { ...preflight, 'Access-Control-Request-Method': 'PATCH' }, 'méthode interdite'],
            ['/customers/me', preflight, 'écriture /me interdite'],
            ['/mcp', { ...preflight, 'Access-Control-Request-Method': 'POST' }, 'route interne interdite']
        ]) {
            await this.request(gateway, 'Gateway / CORS', 'OPTIONS', endpoint, 403, { headers,
                label: endpoint + ' (' + reason + ')', validate: (_, r) => !r.headers.has('access-control-allow-origin') });
        }
    }

    async reads(username, user) {
        const advisor = username === 'advisor1';
        const own = username === 'client1' ? 1 : 2;
        for (const destination of destinations) {
            const scope = destination.name + ' / ' + username;
            const auth = { user, requiresUser: true };
            const list = await this.request(destination, scope, 'GET', '/customers', advisor ? 200 : 403,
                { ...auth, ...(advisor ? { validate: data => Array.isArray(data) && knownIds.every(id => data.some(c => profile(c, id)))
                    && data.every(c => profile(c, c.id)) } : {}) });
            if (advisor && destination === destinations[0] && list?.valid) {
                this.originalProfiles = knownIds.map(id => list.data.find(c => c.id === id));
            }
            await this.request(destination, scope, 'GET', '/customers/me', advisor ? 403 : 200,
                { ...auth, ...(advisor ? {} : { validate: data => profile(data, own) && user.customerId === own }) });
            for (const id of knownIds) {
                const allowed = advisor || id === own;
                await this.request(destination, scope, 'GET', '/customers/' + id, allowed ? 200 : 403,
                    { ...auth, ...(allowed ? { validate: data => profile(data, id) } : {}) });
            }
            if (!advisor) {
                const foreign = own === 1 ? 2 : 1;
                await this.request(destination, scope, 'GET', '/customers/' + foreign, 403,
                    { ...auth, headers: { ...forged, 'X-User-Id': String(foreign) }, label: '/customers/' + foreign + ' (identité et rôle falsifiés)' });
                await this.request(destination, scope, 'GET', '/customers/me', 200,
                    { ...auth, headers: { ...forged, 'X-User-Id': String(foreign) }, label: '/customers/me (identité falsifiée)', validate: data => profile(data, own) });
                await this.request(destination, scope, 'GET', '/customers/9223372036854775807', 403, auth);
            } else {
                for (const endpoint of ['/customers/1/extra', '/actuator/info', ...(destination === destinations[0] ? ['/mcp', '/chat/extra'] : ['/v3/api-docs', '/h2-console'])]) {
                    await this.request(destination, scope, 'GET', endpoint, 403, auth);
                }
            }
        }
        if (!advisor) {
            const auth = { user, requiresUser: true, validate: (_, r) => r.headers.get('access-control-allow-origin') === origin };
            await this.request(destinations[0], 'Gateway / CORS / ' + username, 'GET', '/customers/me', 200,
                { ...auth, headers: { Origin: origin }, validate: (data, r) => profile(data, own) && auth.validate(data, r) });
            await this.request(destinations[0], 'Gateway / CORS / ' + username, 'GET', '/customers/me', 403,
                { user, requiresUser: true, headers: { Origin: 'http://untrusted.example' }, label: '/customers/me (origine étrangère)' });
        }
    }

    async createFixture(destination, advisor, label, subject) {
        if (advisor) this.attemptedCreation = true;
        const body = this.payload(label, subject);
        const response = await this.request(destination, destination.name + ' / advisor1', 'POST', '/customers', 201,
            { user: advisor, requiresUser: true, body, label: '/customers (' + label + ')',
                validate: data => this.isTemporary(data) && profile(data, data.id) && data.name === body.name && data.email === body.email });
        if (this.isTemporary(response?.data)) {
            this.temporaryIds.add(response.data.id);
            const fixture = { id: response.data.id, destination, label };
            this.fixtures.set(label, fixture);
            return fixture;
        }
        return null;
    }

    async updateFixture(fixture, destination, advisor, label, subject) {
        const scope = destination.name + ' / advisor1';
        if (!fixture || !this.temporaryIds.has(fixture.id) || fixture.id <= 3) {
            this.block(scope, 'PUT /customers/<temp> (' + label + ')', 200, 'Client temporaire vérifié requis');
            return;
        }
        const body = this.payload(label, subject);
        await this.request(destination, scope, 'PUT', '/customers/' + fixture.id, 200,
            { user: advisor, requiresUser: true, body, label: '/customers/<temp> (' + label + ')',
                validate: data => this.isTemporary(data) && profile(data, fixture.id) && data.name === body.name && data.email === body.email });
    }

    async prepareAdvisor(advisor) {
        for (let index = 0; index < destinations.length; index++) {
            const destination = destinations[index];
            for (const username of ['client1', 'client2']) {
                const label = 'target-' + username + '-' + index;
                const fixture = await this.createFixture(destination, advisor, label);
                await this.updateFixture(fixture, destination, advisor, 'updated-' + label);
            }
        }
    }

    async clientWrites(username, user) {
        for (let index = 0; index < destinations.length; index++) {
            const destination = destinations[index];
            const scope = destination.name + ' / ' + username;
            const fixture = this.fixtures.get('target-' + username + '-' + index);
            const body = this.payload('forbidden-' + username + '-' + index);
            if (user) this.attemptedCreation = true;
            const post = await this.request(destination, scope, 'POST', '/customers', 403,
                { user, requiresUser: true, body, label: '/customers (création fictive interdite)' });
            if (this.isTemporary(post?.data)) this.temporaryIds.add(post.data.id);
            for (const method of ['PUT', 'DELETE']) {
                if (!fixture || !this.temporaryIds.has(fixture.id) || fixture.id <= 3) {
                    this.block(scope, method + ' /customers/<temp>', 403, 'Client temporaire vérifié requis');
                    continue;
                }
                await this.request(destination, scope, method, '/customers/' + fixture.id, 403,
                    { user, requiresUser: true, ...(method === 'PUT' ? { body } : {}), label: '/customers/<temp>' });
            }
        }
    }

    async identityTamper(advisor, client1) {
        const direct = destinations[1];
        if (!advisor || !client1 || client1.customerId !== 1) {
            this.block('Customer direct / advisor1', 'POST /customers (keycloakSubject injecté)', 201, 'ADVISOR et CLIENT associés requis');
            this.block('Customer direct / advisor1', 'PUT /customers/<temp> (keycloakSubject injecté)', 200, 'ADVISOR et CLIENT associés requis');
            this.block('Customer direct / client1', 'GET /customers/me après injection', 200, 'CLIENT associé requis');
            this.block('Customer direct / client1', 'GET /customers/<temp> après injection', 403, 'Client temporaire requis');
            return;
        }
        const fixture = await this.createFixture(direct, advisor, 'keycloakSubject-injecte', client1.claims.sub);
        await this.updateFixture(fixture, direct, advisor, 'keycloakSubject-modifie', client1.claims.sub);
        await this.request(direct, 'Customer direct / client1', 'GET', '/customers/me', 200,
            { user: client1, requiresUser: true, label: '/customers/me après injection', validate: data => profile(data, 1) });
        if (fixture) {
            await this.request(direct, 'Customer direct / client1', 'GET', '/customers/' + fixture.id, 403,
                { user: client1, requiresUser: true, label: '/customers/<temp> après injection' });
        } else this.block('Customer direct / client1', 'GET /customers/<temp> après injection', 403, 'Client temporaire requis');
    }

    async cleanup(getAdvisor) {
        if (!this.attemptedCreation) {
            for (const destination of destinations) this.block(destination.name + ' / advisor1', 'DELETE /customers/<temp>', 204, 'Aucun client temporaire créé');
            this.record('Nettoyage', 'Aucune création exécutée', 'PASS', 'Aucune donnée temporaire à supprimer');
            return;
        }
        let advisor = await getAdvisor();
        if (!advisor) {
            this.record('Nettoyage', 'Suppression des clients temporaires', 'FAIL', 'JWT ADVISOR requis ; nettoyage non confirmé');
            return;
        }
        // Discover even creates which committed before a timeout. Only our unique run marker can be deleted.
        const discover = async () => {
            for (const destination of [destinations[1], destinations[0]]) {
                const result = await this.request(destination, 'Nettoyage', 'GET', '/customers', 200,
                    { user: advisor, requiresUser: true, label: '/customers (inventaire temporaire)', validate: Array.isArray });
                if (result?.status === 200 && Array.isArray(result.data)) return { destination, data: result.data };
            }
            return null;
        };
        let inventory = await discover();
        if (!inventory) {
            this.record('Nettoyage', 'Inventaire des données temporaires', 'FAIL', 'Nettoyage non confirmé');
            return;
        }
        const testedDeletes = new Set();
        for (const customer of inventory.data.filter(c => this.isTemporary(c))) {
            const fixture = [...this.fixtures.values()].find(f => f.id === customer.id);
            const destination = fixture?.destination || inventory.destination;
            advisor = await getAdvisor();
            const deleted = await this.request(destination, destination.name + ' / advisor1', 'DELETE', '/customers/' + customer.id, 204,
                { user: advisor, requiresUser: true, label: '/customers/<temp> (nettoyage ADVISOR)' });
            testedDeletes.add(destination.name);
            if (!deleted?.valid && advisor) {
                const fallback = destinations.find(d => d !== destination);
                await this.request(fallback, 'Nettoyage secours', 'DELETE', '/customers/' + customer.id, 204,
                    { user: advisor, requiresUser: true, label: '/customers/<temp>' });
            }
            if (advisor) await this.request(inventory.destination, 'Nettoyage', 'GET', '/customers/' + customer.id, 404,
                { user: advisor, requiresUser: true, label: '/customers/<temp> après suppression' });
        }
        for (const destination of destinations) {
            if (!testedDeletes.has(destination.name)) this.block(destination.name + ' / advisor1', 'DELETE /customers/<temp>', 204, 'Aucun client temporaire disponible');
        }
        advisor = await getAdvisor();
        inventory = advisor ? await discover() : null;
        const remaining = inventory?.data.filter(c => this.isTemporary(c) || this.temporaryIds.has(c.id));
        this.record('Nettoyage', 'Absence de données temporaires restantes', remaining?.length === 0 ? 'PASS' : 'FAIL',
            remaining ? 'Restantes : ' + remaining.length : 'Nettoyage non vérifié');
        const intact = inventory && this.originalProfiles && this.originalProfiles.every(old => {
            const current = inventory.data.find(c => c.id === old.id);
            return profile(current, old.id) && current.name === old.name && current.email === old.email;
        });
        this.record('Nettoyage', 'Clients de démonstration 1, 2 et 3 préservés', intact ? 'PASS' : 'FAIL');
    }

    async expired(user) {
        for (const destination of destinations) {
            if (!user) {
                this.block(destination.name + ' / expiration', 'GET /customers/1', 401, 'JWT naturellement expiré requis');
                continue;
            }
            await this.request(destination, destination.name + ' / expiration', 'GET', '/customers/1', 401,
                { user, requiresUser: true, expired: true, label: '/customers/1 (JWT naturellement expiré)' });
        }
    }
}

module.exports = { GatewayCustomerCampaign, HttpCampaign };

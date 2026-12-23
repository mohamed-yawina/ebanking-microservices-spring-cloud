const crypto = require('node:crypto');
const { spawnSync } = require('node:child_process');
const { HttpCampaign } = require('./gateway-customer-e2e.cjs');

const destinations = [
    { name: 'Gateway', url: 'http://localhost:8080' },
    { name: 'Ebank direct', url: 'http://localhost:8082' }
];
const customer = { name: 'Customer direct', url: 'http://localhost:8081' };
const forged = { 'X-User-Id': '999', 'X-User-Sub': 'synthetic-sub', 'X-Roles': 'ADVISOR', 'X-Forwarded-User': 'advisor1' };
const missing = '/accounts/' + crypto.randomUUID();
const hasSafeId = a => a && typeof a.id === 'string' && /^[a-zA-Z0-9-]+$/.test(a.id);
const isAccount = a => hasSafeId(a)
    && Number.isSafeInteger(a.customerId) && Number.isFinite(a.balance) && typeof a.type === 'string';
const route = a => '/accounts/' + encodeURIComponent(a.id);
const wait = ms => new Promise(resolve => setTimeout(resolve, ms));
const docker = args => spawnSync('docker', args, { encoding: 'utf8', windowsHide: true, timeout: 45000 });
const healthyContainers = () => {
    const result = docker(['ps', '--filter', 'name=ebanking-', '--format', '{{.Names}} {{.Status}}']);
    return result.status === 0 ? result.stdout.trim().split(/\r?\n/).filter(line => line.endsWith('(healthy)')).length : 0;
};

class EbankCampaign extends HttpCampaign {
    constructor(record, fetchLocal, circuitOnly = false) {
        super(record, fetchLocal);
        this.marker = 'e2e497-' + crypto.randomUUID();
        this.original = null;
        this.customers = [];
        this.fixtures = new Map();
        this.ids = new Set();
        this.balances = new Set();
        this.users = new Map();
        this.circuitOnly = circuitOnly;
    }

    payload(customerId) {
        let balance;
        do { balance = crypto.randomInt(100000000000, 900000000000); }
        while (this.balances.has(balance) || this.original?.some(a => a.balance === balance));
        this.balances.add(balance);
        return { customerId, balance, type: 'CURRENT_ACCOUNT' };
    }

    temporary(a) {
        return this.original && hasSafeId(a) && !this.original.some(old => old.id === a.id)
            && (this.ids.has(a.id) || this.balances.has(a.balance));
    }

    async publicChecks() {
        for (const d of destinations) {
            await this.request(d, d.name, 'GET', '/actuator/health', 200, { validate: a => a?.status === 'UP' && !a.details && !a.components });
            for (const [method, path] of [['GET', '/accounts'], ['GET', missing], ['GET', missing + '/details'], ['GET', '/accounts/customer/9223372036854775807']]) {
                for (const token of [undefined, 'invalid-token']) {
                    await this.request(d, d.name + ' / anonyme', method, path, 401, { token, label: path + (token ? ' (JWT invalide)' : '') });
                }
            }
            await this.request(d, d.name + ' / anonyme', 'GET', missing, 401, { headers: forged, label: '/accounts/<inexistant> (headers falsifiés)' });
        }
    }

    async reads(username, user) {
        if (!user) { this.record(username, 'Matrice Ebank authentifiée', 'BLOCKED', 'JWT validé requis'); return; }
        this.users.set(username, user);
        const advisor = username === 'advisor1';
        if (advisor) {
            const result = await this.request(destinations[0], 'Inventaire', 'GET', '/accounts', 200,
                { user, validate: a => Array.isArray(a) && a.length > 0 && a.every(isAccount) });
            if (result?.valid) this.original = result.data;
            const profiles = await this.request(customer, 'Inventaire', 'GET', '/customers', 200,
                { user, validate: a => Array.isArray(a) && a.length > 0 && a.every(c => Number.isSafeInteger(c.id)) });
            if (profiles?.valid) this.customers = profiles.data;
        }
        if (!this.original || !this.customers.length || (!advisor && !Number.isSafeInteger(user.customerId))) {
            this.record(username, 'Matrice dynamique Ebank', 'BLOCKED', 'Inventaire et association requis'); return;
        }
        if (this.circuitOnly) return;
        const own = user.customerId;
        const auth = { user, requiresUser: true };
        for (const d of destinations) {
            const scope = d.name + ' / ' + username;
            await this.request(d, scope, 'GET', '/accounts', advisor ? 200 : 403, { ...auth, ...(advisor ? { validate: a => Array.isArray(a) && a.every(isAccount) } : {}) });
            for (const c of this.customers) {
                const allowed = advisor || c.id === own;
                await this.request(d, scope, 'GET', '/accounts/customer/' + c.id, allowed ? 200 : 403,
                    { ...auth, ...(allowed ? { validate: a => Array.isArray(a) && a.every(x => isAccount(x) && x.customerId === c.id)
                        && this.original.filter(x => x.customerId === c.id).every(x => a.some(y => y.id === x.id)) } : {}) });
            }
            for (const a of this.original) {
                const allowed = advisor || a.customerId === own;
                for (const details of [false, true]) {
                    await this.request(d, scope, 'GET', route(a) + (details ? '/details' : ''), allowed ? 200 : 403,
                        { ...auth, ...(allowed ? { validate: x => isAccount(x) && x.id === a.id && x.customerId === a.customerId
                            && x.balance === a.balance && (!details || this.matchesCustomer(x.customer, a.customerId)) } : {}) });
                }
            }
            if (!advisor) {
                const other = this.original.find(a => a.customerId !== own);
                if (other) {
                    for (const path of [route(other), route(other) + '/details', '/accounts/customer/' + other.customerId]) {
                        await this.request(d, scope, 'GET', path, 403, { ...auth, headers: { ...forged, 'X-User-Id': String(other.customerId) }, label: path + ' (headers falsifiés)' });
                    }
                } else this.record(scope, 'Headers falsifiés', 'BLOCKED', 'Compte étranger requis');
                await this.request(d, scope, 'GET', missing, 403, auth);
                await this.request(d, scope, 'GET', missing + '/details', 403, auth);
            } else {
                await this.request(d, scope, 'GET', missing, 404, auth);
                await this.request(d, scope, 'GET', '/accounts/not/declared/path', 403, auth);
            }
        }
    }

    matchesCustomer(c, id) {
        const expected = this.customers.find(x => x.id === id);
        return expected && c?.id === id && c.name === expected.name && c.email === expected.email
            && !Object.hasOwn(c, 'keycloakSubject') && !Object.hasOwn(c, 'sub');
    }

    async prepareAdvisor(advisor) {
        if (!this.original || !this.customers.length || !advisor) {
            this.record('CRUD', 'Création et modification ADVISOR', 'BLOCKED', 'Inventaire et JWT requis'); return;
        }
        for (const d of destinations) {
            const body = this.payload(this.customers[0].id);
            const result = await this.request(d, d.name + ' / advisor1', 'POST', '/accounts', 201,
                { user: advisor, body, label: '/accounts (temporaire)', validate: a => this.temporary(a) && a.balance === body.balance });
            if (!this.temporary(result?.data)) continue;
            const a = result.data;
            this.ids.add(a.id);
            this.fixtures.set(d.name, { account: a, destination: d });
            const update = { ...this.payload(body.customerId), type: 'SAVING_ACCOUNT' };
            await this.request(d, d.name + ' / advisor1', 'PUT', route(a), 200,
                { user: advisor, body: update, label: '/accounts/<temp>', validate: x => x?.id === a.id && x.balance === update.balance && x.type === update.type && x.customerId === update.customerId });
            for (const token of [undefined, 'invalid-token']) {
                const suffix = token ? ' (JWT invalide)' : ' (JWT absent)';
                const anonymousBody = this.payload(body.customerId);
                await this.request(d, d.name + ' / anonyme', 'POST', '/accounts', 401,
                    { token, body: anonymousBody, label: '/accounts' + suffix });
                for (const method of ['PUT', 'DELETE']) {
                    await this.request(d, d.name + ' / anonyme', method, route(a), 401,
                        { token, ...(method === 'PUT' ? { body: anonymousBody } : {}), label: '/accounts/<temp>' + suffix });
                }
            }
        }
    }

    async clientWrites(username, user) {
        for (const d of destinations) {
            const scope = d.name + ' / ' + username;
            if (!user || !this.original || !this.customers.some(c => c.id === user.customerId)) { this.record(scope, 'CRUD CLIENT', 'BLOCKED', 'JWT, association et inventaire requis'); continue; }
            const body = this.payload(user.customerId);
            await this.request(d, scope, 'POST', '/accounts', 403, { user, body, label: '/accounts (temporaire)' });
            const fixture = this.fixtures.get(d.name);
            for (const method of ['PUT', 'DELETE']) {
                if (!fixture) { this.block(scope, method + ' /accounts/<temp>', 403, 'Compte temporaire requis'); continue; }
                await this.request(d, scope, method, route(fixture.account), 403,
                    { user, ...(method === 'PUT' ? { body } : {}), label: '/accounts/<temp>' });
            }
        }
    }

    async concurrent() {
        const clients = ['client1', 'client2'].map(name => this.users.get(name));
        const accounts = clients.map(u => this.original?.find(a => a.customerId === u?.customerId));
        if (clients.some(u => !u) || accounts.some(a => !a)) { this.record('Feign', 'Isolation concurrente', 'BLOCKED', 'Deux CLIENT et comptes propres requis'); return; }
        for (const d of destinations) {
            const jobs = [];
            for (let i = 0; i < 3; i++) {
                for (let j = 0; j < clients.length; j++) {
                    const u = clients[j], a = accounts[j], foreign = accounts[1 - j];
                    jobs.push(this.request(d, d.name + ' / Feign concurrent / ' + u.username, 'GET', route(a) + '/details', 200,
                        { user: u, validate: x => x?.id === a.id && x.customerId === u.customerId && this.matchesCustomer(x.customer, u.customerId) }));
                    jobs.push(this.request(d, d.name + ' / Feign concurrent / ' + u.username, 'GET', route(foreign) + '/details', 403, { user: u }));
                }
            }
            await Promise.all(jobs);
        }
    }

    async circuit(getAdvisor, readAssociations, beforeAssociations) {
        const user = this.users.get('client2');
        const clients = ['client1', 'client2'].map(name => this.users.get(name));
        const account = this.original?.find(a => a.customerId === user?.customerId);
        // A restart destroys the H2 in-memory database. Only the known startup seed is reproducible.
        const seed = [[1, 'Mohamed', 'mohamed@gmail.com'], [2, 'Ahmed', 'ahmed@gmail.com'], [3, 'Sara', 'sara@gmail.com']];
        const seedSafe = this.customers.length === seed.length && seed.every(([id, name, email]) =>
            this.customers.some(c => c.id === id && c.name === name && c.email === email));
        const preHealthy = healthyContainers() === 10;
        this.record('Docker', '10 conteneurs healthy avant panne', preHealthy ? 'PASS' : 'FAIL');
        this.record('H2', 'Inventaire Customer compatible avec le seed de démarrage', seedSafe ? 'PASS' : 'FAIL');
        if (!user || !account || clients.some(u => !u || !beforeAssociations?.has(u.claims.sub)) || !seedSafe || !preHealthy) {
            this.record('Circuit Breaker', 'Panne Customer', 'BLOCKED', 'Inventaire H2 reproductible, JWT et conteneurs sains requis');
            return;
        }
        const checkProfiles = async phase => {
            let valid = true;
            for (const client of clients) {
                for (const d of [customer, destinations[0]]) {
                    const result = await this.request(d, phase + ' / ' + d.name + ' / ' + client.username, 'GET', '/customers/me', 200,
                        { user: client, validate: c => this.matchesCustomer(c, client.customerId) });
                    valid = valid && !!result?.valid;
                }
            }
            return valid;
        };
        if (!await checkProfiles('Avant panne')) {
            this.record('Circuit Breaker', 'Panne Customer', 'BLOCKED', 'Associations non confirmées avant arrêt');
            return;
        }
        const baseline = await this.request(destinations[1], 'Avant panne', 'GET', route(account) + '/details', 200,
            { user, validate: x => x?.id === account.id && this.matchesCustomer(x.customer, user.customerId) });
        if (!baseline?.valid || clients.some(u => u.claims.exp * 1000 - Date.now() < 120000)) {
            this.record('Circuit Breaker', 'Panne Customer', 'BLOCKED', 'Référence HTTP 200 et JWT suffisamment valides requis');
            return;
        }
        try {
            const stopped = docker(['stop', '--time', '15', 'ebanking-customer']);
            const state = docker(['inspect', '--format', '{{.State.Running}}', 'ebanking-customer']);
            const stoppedOk = stopped.status === 0 && state.status === 0 && state.stdout.trim() === 'false';
            this.record('Docker', 'Customer arrêté', stoppedOk ? 'PASS' : 'FAIL');
            if (!stoppedOk) return;
            const generic = (data, response, text) => !text.trim() || (data && !Array.isArray(data) && data.status === 503
                && Object.keys(data).every(k => ['timestamp', 'status', 'error', 'path', 'message', 'title', 'detail', 'type', 'instance'].includes(k))
                && Object.values(data).every(v => typeof v === 'string' || typeof v === 'number')
                && ['path', 'instance'].every(k => data[k] === undefined || data[k] === route(account) + '/details')
                && (data.type === undefined || data.type === 'about:blank')
                && (data.timestamp === undefined || /^\d{4}-\d{2}-\d{2}T[\d:.+Z-]+$/.test(data.timestamp))
                && ['message', 'detail', 'title', 'error'].every(k => data[k] === undefined || /^(|Service Unavailable|Customer Service unavailable|No message available)$/i.test(data[k])));
            for (let i = 0; i < 4; i++) {
                for (const d of destinations) {
                    await this.request(d, 'Circuit Breaker / ' + d.name, 'GET', route(account) + '/details', 503,
                        { user, validate: generic, label: '/accounts/<own>/details (Customer indisponible)' });
                }
            }
        } catch (_) {
            this.record('Circuit Breaker', 'Panne Customer', 'FAIL', 'Scénario interrompu');
        } finally {
            // Always attempt restart, including an interrupted/failed stop or HTTP test.
            let started = docker(['start', 'ebanking-customer']);
            if (started.status !== 0) started = docker(['start', 'ebanking-customer']);
            this.record('Docker', 'Restauration Customer (start)', started.status === 0 ? 'PASS' : 'FAIL');
            const deadline = Date.now() + 120000;
            let recovered = false;
            while (Date.now() < deadline) {
                const customerState = docker(['inspect', '--format', '{{.State.Health.Status}}', 'ebanking-customer']);
                if (customerState.status === 0 && customerState.stdout.trim() === 'healthy') {
                    try {
                        const response = await this.fetchLocal(destinations[1].url + route(account) + '/details',
                            { headers: { Authorization: 'Bearer ' + user.token } });
                        if (response.status === 200) recovered = true;
                    } catch (_) { /* Wait for discovery and circuit recovery. */ }
                }
                if (recovered && healthyContainers() === 10) break;
                await wait(3000);
            }
            this.record('Docker', '10 conteneurs healthy après restauration', healthyContainers() === 10 ? 'PASS' : 'FAIL');
            this.record('Circuit Breaker', 'Retour du service et fermeture du circuit', recovered ? 'PASS' : 'FAIL');
            const after = readAssociations();
            const unchanged = after && after.size === beforeAssociations.size && [...beforeAssociations].every(([sub, id]) => after.get(sub) === id);
            this.record('Associations', 'Configuration Keycloak identique après restauration', unchanged ? 'PASS' : 'FAIL');
            const advisor = await getAdvisor();
            await this.request(customer, 'H2 après restauration', 'GET', '/customers', 200,
                { user: advisor, requiresUser: true, validate: list => Array.isArray(list) && list.length === this.customers.length
                    && list.every(c => this.matchesCustomer(c, c.id)) && this.customers.every(c => list.some(x => x.id === c.id)) });
            await checkProfiles('Après restauration');
            for (const d of destinations) {
                await this.request(d, 'Après restauration / ' + d.name, 'GET', route(account) + '/details', 200,
                    { user, validate: x => x?.id === account.id && this.matchesCustomer(x.customer, user.customerId) });
                await this.request(d, 'Après restauration / ' + d.name, 'GET', '/accounts', 200,
                    { user: advisor, requiresUser: true, validate: list => Array.isArray(list) && list.length === this.original.length
                        && this.original.every(a => list.some(x => x.id === a.id && x.customerId === a.customerId && x.balance === a.balance && x.type === a.type && x.createdAt === a.createdAt)) });
            }
        }
    }

    async cleanup(getAdvisor) {
        if (!this.balances.size) return;
        const discover = async () => {
            for (const d of [...destinations].reverse()) {
                const result = await this.request(d, 'Nettoyage', 'GET', '/accounts', 200,
                    { user: await getAdvisor(), requiresUser: true, validate: a => Array.isArray(a) && a.every(hasSafeId) });
                if (result?.valid) return result.data;
            }
            return null;
        };
        const inventory = await discover();
        if (!inventory) { this.record('Nettoyage', 'Inventaire temporaire', 'FAIL', 'Nettoyage non confirmé'); return; }
        const deletedVia = new Set();
        for (const a of inventory.filter(x => this.temporary(x))) {
            const fixture = [...this.fixtures.values()].find(f => f.account.id === a.id);
            const d = fixture?.destination || destinations[1];
            const result = await this.request(d, d.name + ' / advisor1', 'DELETE', route(a), 204,
                { user: await getAdvisor(), requiresUser: true, label: '/accounts/<temp>' });
            if (result?.valid) deletedVia.add(d.name);
            else await this.request(destinations.find(x => x !== d), 'Nettoyage secours', 'DELETE', route(a), 204,
                { user: await getAdvisor(), requiresUser: true, label: '/accounts/<temp>' });
            await this.request(d, 'Nettoyage', 'GET', route(a), 404, { user: await getAdvisor(), requiresUser: true, label: '/accounts/<temp> après suppression' });
        }
        for (const d of destinations) if (!deletedVia.has(d.name)) this.block(d.name, 'DELETE /accounts/<temp> ADVISOR', 204, 'Suppression ADVISOR non confirmée');
        const remaining = await discover();
        this.record('Nettoyage', 'Aucun compte temporaire restant', remaining && !remaining.some(a => this.temporary(a)) ? 'PASS' : 'FAIL');
        this.record('Nettoyage', 'Comptes initiaux préservés', remaining && this.original.every(a => remaining.some(x => x.id === a.id && x.customerId === a.customerId && x.balance === a.balance && x.type === a.type && x.createdAt === a.createdAt)) ? 'PASS' : 'FAIL');
    }

    async expired(user) {
        for (const d of destinations) {
            for (const path of ['/accounts', missing, missing + '/details', '/accounts/customer/9223372036854775807']) {
                await this.request(d, d.name + ' / expiration', 'GET', path, 401,
                    { user, requiresUser: true, expired: true, label: path + ' (JWT naturellement expiré)' });
            }
        }
    }
}

module.exports = { EbankCampaign };

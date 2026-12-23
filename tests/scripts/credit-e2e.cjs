// Real Credit E2E. Requests go through the deployed Gateway; only controlled fixture cleanup uses PostgreSQL.
const crypto = require('node:crypto');
const { spawnSync } = require('node:child_process');
const { acquire, validateToken, request, config, oidc } = require('./credit-gateway-smoke.cjs');
const { chromium } = require('playwright-core');

const gateway = 'http://localhost:8080';
const creditContainer = 'ebanking-credit';
const database = 'ebanking-credit-db';
const results = [];
const attempts = [];
const created = [];
const runId = crypto.randomUUID();
const reason = `E2E fictif ${runId}`;
const persistenceOnly = process.argv.includes('--persistence-only');
let baseline;
let originalContainers;
let jwks;
let browser;
let interrupted = false;
process.on('SIGINT', () => { interrupted = true; });

function record(label, state) { results.push(state); console.log(`${state} | ${label}`); }
function check(label, ok) { record(label, ok ? 'PASS' : 'FAIL'); return Boolean(ok); }
function requireCheck(label, ok) { if (!check(label, ok)) throw Error('Required check failed'); }
function docker(args, input) {
    const result = spawnSync('docker', args, { encoding: 'utf8', input, timeout: 30000, windowsHide: true });
    if (result.status !== 0) throw Error('Docker operation failed');
    return result.stdout.trim();
}
function sql(statement) {
    return docker(['exec', '-i', database, 'sh', '-c', 'export PGPASSWORD="$CREDIT_DB_PASSWORD"; exec psql -X -h 127.0.0.1 -U "$CREDIT_DB_USERNAME" -d "$POSTGRES_DB" -Atq -v ON_ERROR_STOP=1'], statement + '\n');
}
function quote(value) { return "'" + String(value).replaceAll("'", "''") + "'"; }
function containers() {
    return docker(['ps', '--filter', 'name=ebanking-', '--format', '{{.Names}} {{.ID}}']).split(/\r?\n/).filter(Boolean).sort().join('\n');
}
function allHealthy() {
    const states = docker(['ps', '--filter', 'name=ebanking-', '--format', '{{.Names}} {{.Status}}']).split(/\r?\n/).filter(Boolean);
    return states.length === 12 && states.every(s => s.endsWith('(healthy)'));
}
function fingerprint() {
    return sql("SELECT count(*)::text || ':' || md5(coalesce(string_agg(to_jsonb(c)::text, ',' ORDER BY id), '')) FROM public.credit_requests c;");
}
function rowsFor(attempt) {
    // Marker amounts were confirmed absent before submission. The duration and database time further constrain discovery.
    return JSON.parse(sql(`SELECT coalesce(json_agg(to_jsonb(c) ORDER BY c.id), '[]'::json) FROM public.credit_requests c WHERE amount = ${attempt.amount}::numeric AND duration_months = ${attempt.duration} AND submitted_at >= ${quote(attempt.since)}::timestamptz;`));
}
function reserveFixture(duration = 12) {
    let amount;
    do {
        amount = String(1000 + crypto.randomBytes(5).readUIntBE(0, 5) / 1e12);
    } while (attempts.some(a => a.amount === amount) || sql(`SELECT count(*) FROM public.credit_requests WHERE amount = ${amount}::numeric;`) !== '0');
    const attempt = { amount, duration, since: sql("SELECT (clock_timestamp() - interval '5 seconds')::text;"), response: null };
    attempts.push(attempt);
    return attempt;
}
function fixtureBody(attempt) { return { amount: Number(attempt.amount), durationMonths: attempt.duration }; }
function creditPath(row) { return `/credits/${encodeURIComponent(row.reference)}`; }
function errorSafe(result, token) {
    return !result.text.includes(token || '\u0000') && !/eyJ[A-Za-z0-9_-]+\.[A-Za-z0-9_-]+\.[A-Za-z0-9_-]+/.test(result.text)
        && !/"(?:customerId|advisorSubject|email|amount|decisionReason|keycloakSubject|access_token)"\s*:/i.test(result.text);
}
async function fresh(user) {
    if (!user) return undefined;
    if (user.claims.exp > Date.now()/1000 + 30) return user.token;
    if (!user.refreshToken) throw Error('Refresh token unavailable');
    const response = await request(oidc + '/token', {method:'POST',headers:{'Content-Type':'application/x-www-form-urlencoded'},
        body:new URLSearchParams({grant_type:'refresh_token',client_id:config.client_id,refresh_token:user.refreshToken})});
    if (!response.ok) throw Error('Token refresh failed');
    const payload = await response.json();
    const claims = validateToken(payload.access_token,user.username,user.role,jwks);
    if (!claims || claims.sub !== user.claims.sub) throw Error('Refreshed identity mismatch');
    user.claims=claims; user.token=payload.access_token; user.refreshToken=payload.refresh_token;
    return user.token;
}
async function api(user, method, path, body, headers = {}) {
    if (interrupted) throw Error('Interrupted');
    const token = typeof user === 'string' ? user : await fresh(user);
    const response = await request(gateway + path, {method,headers:{...(token?{Authorization:`Bearer ${token}`} : {}),
        ...(body===undefined?{}:{'Content-Type':'application/json'}),...headers},body:body===undefined?undefined:JSON.stringify(body)});
    const text=await response.text(); let data; try {data=JSON.parse(text);} catch {data=null;}
    return {status:response.status,data,text,token};
}
async function expect(label,user,method,path,status,body,headers) {
    const r=await api(user,method,path,body,headers);
    check(`${label} HTTP ${status} (observe ${r.status})`,r.status===status&&(status<400||errorSafe(r,r.token)));
    return r;
}
async function login(username,role) {
    const identity = await acquire(browser,username,role,jwks,check);
    return {...identity,username,role};
}
async function identifyClient(user) {
    const profile=await api(user,'GET','/customers/me');
    requireCheck(`${user.username} association Customer reelle`,profile.status===200&&Number.isSafeInteger(profile.data?.id)&&profile.data.id>0);
    user.customerId=profile.data.id;
}
async function create(user,duration,headers) {
    const attempt=reserveFixture(duration);
    const r=await api(user,'POST','/credits',fixtureBody(attempt),headers);
    // Store the marker before validation so cleanup still works if the response is lost or malformed.
    const row=r.data;
    if(r.status===201&&row?.id)attempt.response=row;
    requireCheck(`${user.username} creation PENDING ANGULAR`,r.status===201&&typeof row?.id==='string'&&typeof row.reference==='string'
        &&row.reference.startsWith('CR-')&&row.customerId===user.customerId&&row.status==='PENDING'&&row.channel==='ANGULAR'
        &&Number(row.amount)===Number(attempt.amount)&&row.durationMonths===duration&&row.version===0
        &&row.decidedAt===null&&row.advisorSubject===null&&row.decisionReason===null&&Number.isFinite(Date.parse(row.submittedAt)));
    requireCheck('Demande identifiee en base par marqueur unique',rowsFor(attempt).length===1&&rowsFor(attempt)[0].id===row.id);
    created.push(row);return row;
}
async function ownList(user, own, foreign) {
    const r=await api(user,'GET','/credits/me?page=0&size=100',undefined,{'X-Customer-Id':String(foreign.customerId),'X-Roles':'ADVISOR'});
    check(`${user.username} liste personnelle`,r.status===200&&Array.isArray(r.data?.content)&&r.data.content.every(c=>c.customerId===user.customerId)
        &&r.data.content.some(c=>c.id===own.id)&&!r.data.content.some(c=>c.id===foreign.id));
}
function validDecision(row, before, advisor, status, expectedReason) {
    return row?.id===before.id&&row.reference===before.reference&&row.customerId===before.customerId&&row.channel==='ANGULAR'
        &&row.status===status&&row.version===1&&row.advisorSubject===advisor.claims.sub&&row.decisionReason===expectedReason
        &&Date.parse(row.submittedAt)===Date.parse(before.submittedAt)&&Number.isFinite(Date.parse(row.decidedAt))
        &&Date.parse(row.decidedAt)>=Date.parse(row.submittedAt);
}
async function cleanup() {
    let success=true;
    for (const attempt of attempts) {
        try {
            const rows=rowsFor(attempt);
            for(const row of rows) {
                // The ID, reference and unguessable amount identify this run only; no unscoped DELETE.
                const removed=sql(`DELETE FROM public.credit_requests WHERE id=${quote(row.id)}::uuid AND reference=${quote(row.reference)} AND amount=${attempt.amount}::numeric AND duration_months=${attempt.duration} AND submitted_at >= ${quote(attempt.since)}::timestamptz RETURNING id;`);
                if(removed!==row.id)success=false;
            }
            if(rowsFor(attempt).length!==0)success=false;
        } catch {success=false;}
    }
    if(baseline!==undefined) {
        try{check('Nettoyage controle et empreinte des donnees initiales intacte',success&&fingerprint()===baseline);}catch{record('Verification nettoyage indisponible','FAIL');}
    }
}
async function waitCredit() {
    const deadline=Date.now()+150000;
    while(Date.now()<deadline){
        try{if(docker(['inspect','--format','{{.State.Health.Status}}',creditContainer])==='healthy')return true;}catch{}
        await new Promise(resolve=>setTimeout(resolve,2000));
    }
    return false;
}

async function waitGateway(advisor) {
    // Eureka registry refresh and the Gateway load-balancer cache can lag behind the container healthcheck.
    const deadline = Date.now() + 90000;
    let unavailable = 0;
    while (Date.now() < deadline) {
        const result = await api(advisor, 'GET', '/credits?page=0&size=1');
        if (result.status === 200 && Array.isArray(result.data?.content)) {
            console.log(`INFO | Gateway reachable after restart; transient 503 responses=${unavailable}`);
            return true;
        }
        if (result.status !== 503 || !errorSafe(result, result.token)) return false;
        unavailable++;
        await new Promise(resolve => setTimeout(resolve, 3000));
    }
    return false;
}

async function verifyPersistence(advisor, client1, client2, a, c, finalized) {
    const dbBefore = attempts.map(rowsFor);
    requireCheck('Trois demandes fictives en base, aucune ecriture sur refus', dbBefore.flat().length === 3);
    docker(['restart', '--time', '10', creditContainer]);
    requireCheck('Credit Service healthy apres son seul redemarrage', await waitCredit());
    requireCheck('Persistance PostgreSQL exacte apres redemarrage', JSON.stringify(dbBefore) === JSON.stringify(attempts.map(rowsFor)));
    requireCheck('Routage Gateway retabli apres convergence Eureka', await waitGateway(advisor));
    for (const row of finalized) {
        const r = await api(advisor, 'GET', creditPath(row));
        check(`Decision relue via Gateway apres redemarrage (HTTP ${r.status})`, r.status === 200 && r.data?.id === row.id
            && r.data.status === row.status && r.data.version === 1 && r.data.advisorSubject === advisor.claims.sub);
    }
    await ownList(client1, a, c);
    await ownList(client2, c, a);
}

async function persistenceCampaign() {
    const client1 = await login('client1', 'CLIENT'); await identifyClient(client1);
    const a = await create(client1, 12);
    const b = await create(client1, 18);
    const client2 = await login('client2', 'CLIENT'); await identifyClient(client2);
    requireCheck('Associations client distinctes', client1.customerId !== client2.customerId);
    const c = await create(client2, 24);
    const advisor = await login('advisor1', 'ADVISOR');
    const accepted = await api(advisor, 'PATCH', creditPath(a) + '/accept');
    const acceptedSecond = await api(advisor, 'PATCH', creditPath(b) + '/accept');
    const refused = await api(advisor, 'PATCH', creditPath(c) + '/refuse', { decisionReason: reason });
    requireCheck('Decisions de la reprise validees', accepted.status === 200 && validDecision(accepted.data, a, advisor, 'ACCEPTED', null)
        && acceptedSecond.status === 200 && validDecision(acceptedSecond.data, b, advisor, 'ACCEPTED', null)
        && refused.status === 200 && validDecision(refused.data, c, advisor, 'REFUSED', reason));
    await verifyPersistence(advisor, client1, client2, a, c, [accepted.data, acceptedSecond.data, refused.data]);
}

async function main() {
    originalContainers=containers();requireCheck('12 conteneurs healthy avant campagne',allHealthy());
    baseline=fingerprint();
    if (!persistenceOnly) {
        await expect('JWT absent',null,'GET','/credits/me',401);
        await expect('JWT invalide','invalid-token','GET','/credits',401);
    }
    const j=await request(oidc+'/certs');if(!j.ok)throw Error('JWKS unavailable');jwks=await j.json();
    browser=await chromium.launch({channel:'chrome',headless:false});
    if (persistenceOnly) {
        await persistenceCampaign();
        return;
    }
    const client1=await login('client1','CLIENT');await identifyClient(client1);
    const a=await create(client1,12,{'X-Customer-Id':'999','X-Submission-Channel':'TELEGRAM','X-Roles':'ADVISOR'});
    const b=await create(client1,18);
    await expect('Montant invalide',client1,'POST','/credits',400,{amount:0,durationMonths:12});
    await expect('Duree invalide',client1,'POST','/credits',400,{amount:100,durationMonths:0});
    for(const [field,value] of [['customerId',999],['channel','TELEGRAM'],['status','ACCEPTED'],['advisorSubject','fake']]){
        const fixture=reserveFixture(12);await expect(`Creation refuse champ ${field}`,client1,'POST','/credits',400,{...fixtureBody(fixture),[field]:value});
    }
    await expect('CLIENT liste globale interdite',client1,'GET','/credits',403,undefined,{'X-Roles':'ADVISOR'});
    await expect('CLIENT decision interdite',client1,'PATCH',creditPath(a)+'/accept',403);
    const client2=await login('client2','CLIENT');await identifyClient(client2);
    requireCheck('Associations client distinctes',client1.customerId!==client2.customerId&&client1.claims.sub!==client2.claims.sub);
    const c=await create(client2,24);
    requireCheck('References et UUID distincts',new Set(created.map(x=>x.reference)).size===3&&new Set(created.map(x=>x.id)).size===3);
    for(const [user,own,foreign] of [[client1,a,c],[client2,c,a]]){
        await ownList(user,own,foreign);
        const r=await api(user,'GET',creditPath(own));check(`${user.username} consultation propre`,r.status===200&&r.data?.id===own.id&&r.data.customerId===user.customerId);
        await expect(`${user.username} consultation etrangere`,user,'GET',creditPath(foreign),404,undefined,{'X-Customer-Id':String(foreign.customerId),'X-Roles':'ADVISOR'});
    }
    const advisor=await login('advisor1','ADVISOR');
    requireCheck('Identites CLIENT/ADVISOR distinctes',new Set([client1.claims.sub,client2.claims.sub,advisor.claims.sub]).size===3);
    await expect('ADVISOR profil CLIENT interdit',advisor,'GET','/credits/me',403);
    const forbidden=reserveFixture(12);await expect('ADVISOR creation interdite',advisor,'POST','/credits',403,fixtureBody(forbidden));
    const from=new Date(Math.min(...created.map(x=>Date.parse(x.submittedAt)))-1000).toISOString();
    const to=new Date(Math.max(...created.map(x=>Date.parse(x.submittedAt)))+1000).toISOString();
    const filter=`status=PENDING&channel=ANGULAR&from=${encodeURIComponent(from)}&to=${encodeURIComponent(to)}`;
    const p0=await api(advisor,'GET',`/credits?${filter}&size=1&page=0`);
    const p1=await api(advisor,'GET',`/credits?${filter}&size=1&page=1`);
    check('ADVISOR pagination stable',p0.status===200&&p1.status===200&&p0.data?.content?.length===1&&p1.data?.content?.length===1
        &&p0.data.totalElements===p1.data.totalElements&&p0.data.totalElements>=3&&p0.data.content[0].id!==p1.data.content[0].id);
    const filtered=await api(advisor,'GET',`/credits?${filter}&size=100&page=0`);
    check('ADVISOR filtre statut canal periode',filtered.status===200&&Array.isArray(filtered.data?.content)&&created.every(row=>filtered.data.content.some(x=>x.id===row.id))
        &&filtered.data.content.every(x=>x.status==='PENDING'&&x.channel==='ANGULAR'&&Date.parse(x.submittedAt)>=Date.parse(from)&&Date.parse(x.submittedAt)<Date.parse(to)));
    const telegram=await api(advisor,'GET',`/credits?channel=TELEGRAM&from=${encodeURIComponent(from)}&to=${encodeURIComponent(to)}`);
    check('Filtre canal exclut les demandes ANGULAR',telegram.status===200&&Array.isArray(telegram.data?.content)&&telegram.data.content.every(x=>x.channel==='TELEGRAM')&&!telegram.data.content.some(x=>created.some(row=>row.id===x.id)));
    await expect('Refus sans motif',advisor,'PATCH',creditPath(c)+'/refuse',400,{});
    await expect('Identite conseiller injectee dans payload',advisor,'PATCH',creditPath(c)+'/refuse',400,{decisionReason:reason,advisorSubject:'fake'});
    const accepted=await api(advisor,'PATCH',creditPath(a)+'/accept',undefined,{'X-Advisor-Subject':'fake'});
    requireCheck('Acceptation et metadonnees conseiller',accepted.status===200&&validDecision(accepted.data,a,advisor,'ACCEPTED',null));
    const refused=await api(advisor,'PATCH',creditPath(c)+'/refuse',{decisionReason:reason});
    requireCheck('Refus motive et metadonnees conseiller',refused.status===200&&validDecision(refused.data,c,advisor,'REFUSED',reason));
    await expect('Double decision conflit',advisor,'PATCH',creditPath(a)+'/refuse',409,{decisionReason:reason});
    await fresh(advisor);
    const concurrent=await Promise.all([api(advisor,'PATCH',creditPath(b)+'/accept'),api(advisor,'PATCH',creditPath(b)+'/refuse',{decisionReason:reason})]);
    const winner=concurrent.find(r=>r.status===200),loser=concurrent.find(r=>r.status===409);
    requireCheck('Deux decisions concurrentes une seule reussite',Boolean(winner&&loser&&errorSafe(loser,loser.token)
        &&['ACCEPTED','REFUSED'].includes(winner.data?.status)&&validDecision(winner.data,b,advisor,winner.data.status,winner.data.status==='REFUSED'?reason:null)));
    const latest=await api(advisor,'GET',creditPath(b));
    check('Decision concurrente version unique persistante',latest.status===200&&latest.data?.status===winner.data.status&&latest.data.version===1);
    const finalized=[accepted.data,winner.data,refused.data];
    for(const row of finalized){const r=await api(advisor,'GET',creditPath(row));check('ADVISOR decision consultable',r.status===200&&r.data?.id===row.id&&r.data.status===row.status&&r.data.advisorSubject===advisor.claims.sub);}
    await verifyPersistence(advisor,client1,client2,a,c,finalized);
}
main().catch(()=>record('Campagne incomplete (prerequis ou transport)','BLOCKED')).finally(async()=>{
    if(browser)await browser.close().catch(()=>{});
    await cleanup();
    if(originalContainers!==undefined){try{check('12 conteneurs healthy et memes IDs',allHealthy()&&containers()===originalContainers);}catch{record('Verification Docker indisponible','FAIL');}}
    const count=state=>results.filter(x=>x===state).length;
    console.log(`PASS ${count('PASS')} | FAIL ${count('FAIL')} | BLOCKED ${count('BLOCKED')}`);
    process.exitCode=count('FAIL')?1:count('BLOCKED')?2:0;
});

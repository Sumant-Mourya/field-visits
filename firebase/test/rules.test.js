// Checks who can see and change what, against the real rules in the Firestore emulator.
// Run with `npm test` in this folder.
import { after, before, beforeEach, test } from 'node:test';
import { readFileSync } from 'node:fs';
import { assertFails, assertSucceeds, initializeTestEnvironment } from '@firebase/rules-unit-testing';
import {
  Bytes, Timestamp, collection, deleteDoc, doc, getDoc, getDocs, limit, orderBy, query, runTransaction,
  serverTimestamp, setDoc, updateDoc, where, writeBatch,
} from 'firebase/firestore';

let env;

before(async () => {
  env = await initializeTestEnvironment({
    projectId: 'demo-field-visits',
    firestore: { rules: readFileSync(new URL('../firestore.rules', import.meta.url), 'utf8') },
  });
});
after(() => env.cleanup());

const as = (uid) => env.authenticatedContext(uid, { email: `${uid}@example.com` }).firestore();

const person = (name, uid, role, companyId, extra = {}) => ({
  name, email: `${uid}@example.com`, role, companyId, active: true, createdAt: serverTimestamp(), ...extra,
});

const visit = (agentId, agentName, extra = {}) => ({
  agentId, agentName, shopId: 'shop1', shopName: 'Verma Stores', outcome: 'ORDER_PLACED', note: '',
  loggedAt: Timestamp.now(), receivedAt: serverTimestamp(), lat: 28.6, lng: 77.2, accuracy: 5,
  locatedAt: Timestamp.now(), photoHash: 'a'.repeat(64), ...extra,
});

const photo = (agentId) => ({ agentId, jpeg: Bytes.fromUint8Array(new Uint8Array([1, 2, 3])) });

function sendVisit(db, companyId, id, data) {
  const batch = writeBatch(db);
  batch.set(doc(db, `companies/${companyId}/visits/${id}`), data);
  batch.set(doc(db, `companies/${companyId}/visits/${id}/photo/full`), photo(data.agentId));
  batch.set(doc(db, `companies/${companyId}/visits/${id}/photo/thumb`), photo(data.agentId));
  return batch.commit();
}

function startCompany(uid, companyId) {
  const db = as(uid);
  const batch = writeBatch(db);
  batch.set(doc(db, `companies/${companyId}`), { name: 'Acme', ownerId: uid, createdAt: serverTimestamp() });
  batch.set(doc(db, `users/${uid}`), person('Olive Owner', uid, 'owner', companyId));
  return batch.commit();
}

const addAgent = (by, uid, name, companyId) => setDoc(doc(as(by), `users/${uid}`), person(name, uid, 'agent', companyId));

// Two companies. The first has an owner and two agents, and one visit from the first agent.
beforeEach(async () => {
  await env.clearFirestore();
  await startCompany('owner', 'acme');
  await startCompany('rival', 'other');
  await addAgent('owner', 'asha', 'Asha', 'acme');
  await addAgent('owner', 'ben', 'Ben', 'acme');
  await sendVisit(as('asha'), 'acme', 'v1', visit('asha', 'Asha'));
});

test('signed-out callers see nothing', async () => {
  const db = env.unauthenticatedContext().firestore();
  await assertFails(getDoc(doc(db, 'companies/acme/visits/v1')));
  await assertFails(getDoc(doc(db, 'users/asha')));
  await assertFails(getDoc(doc(db, 'users/nobody')));
});

test('anyone can ask for newer versions of the app, but nobody can publish or change one', async () => {
  await env.withSecurityRulesDisabled((admin) =>
    setDoc(doc(admin.firestore(), 'updates/2.1.0'), { versionCode: 5, update: 'optional' }));
  const newer = (db, most) => getDocs(query(collection(db, 'updates'), where('versionCode', '>', 4),
    orderBy('versionCode', 'desc'), ...(most ? [limit(most)] : [])));
  for (const db of [env.unauthenticatedContext().firestore(), as('asha'), as('owner')]) {
    const found = await assertSucceeds(newer(db, 10));
    if (found.size !== 1) throw new Error(`expected 1 update, got ${found.size}`);
    await assertFails(newer(db));
    await assertFails(updateDoc(doc(db, 'updates/2.1.0'), { update: 'compulsory' }));
    await assertFails(setDoc(doc(db, 'updates/9.9.9'), { versionCode: 99, update: 'compulsory' }));
    await assertFails(deleteDoc(doc(db, 'updates/2.1.0')));
  }
});

test('what the developer decided about someone\'s updates can\'t be changed from a phone', async () => {
  await env.withSecurityRulesDisabled((admin) =>
    updateDoc(doc(admin.firestore(), 'users/asha'), { update: 'compulsory' }));
  await assertFails(updateDoc(doc(as('asha'), 'users/asha'), { update: 'optional' }));
  await assertFails(updateDoc(doc(as('owner'), 'users/asha'), { update: 'optional' }));
  await assertSucceeds(updateDoc(doc(as('owner'), 'users/asha'), { active: false }));
});

test('an owner sees every visit and photo in their company', async () => {
  const db = as('owner');
  const all = await assertSucceeds(getDocs(collection(db, 'companies/acme/visits')));
  if (all.size !== 1) throw new Error(`expected 1 visit, got ${all.size}`);
  await assertSucceeds(getDoc(doc(db, 'companies/acme/visits/v1/photo/full')));
});

// The exact queries the app makes: a rule that can't be proven for a query refuses all of it.
test('an owner can list their agents and look for a photo used twice', async () => {
  const db = as('owner');
  const agents = await assertSucceeds(getDocs(query(
    collection(db, 'users'), where('companyId', '==', 'acme'), where('role', '==', 'agent'))));
  if (agents.size !== 2) throw new Error(`expected 2 agents, got ${agents.size}`);
  await assertSucceeds(getDocs(query(collection(db, 'companies/acme/visits'), where('photoHash', '==', 'a'.repeat(64)))));
});

test('an owner sees nothing of another company', async () => {
  const db = as('rival');
  await assertFails(getDoc(doc(db, 'companies/acme')));
  await assertFails(getDocs(collection(db, 'companies/acme/visits')));
  await assertFails(getDoc(doc(db, 'companies/acme/visits/v1')));
  await assertFails(getDoc(doc(db, 'companies/acme/visits/v1/photo/full')));
  await assertFails(getDocs(collection(db, 'companies/acme/shops')));
  await assertFails(getDoc(doc(db, 'users/asha')));
  await assertFails(getDocs(query(collection(db, 'users'), where('companyId', '==', 'acme'))));
});

test('an agent sees their own visits, not a colleague\'s', async () => {
  await assertSucceeds(getDocs(query(collection(as('asha'), 'companies/acme/visits'), where('agentId', '==', 'asha'))));
  await assertFails(getDocs(collection(as('asha'), 'companies/acme/visits')));
  await assertFails(getDoc(doc(as('ben'), 'companies/acme/visits/v1')));
  await assertFails(getDoc(doc(as('ben'), 'companies/acme/visits/v1/photo/thumb')));
  await assertFails(getDocs(query(collection(as('ben'), 'users'), where('companyId', '==', 'acme'))));
});

test('sending the same visit twice stores it once', async () => {
  const db = as('asha');
  const ref = doc(db, 'companies/acme/visits/v2');
  const send = () => runTransaction(db, async (tx) => {
    if ((await tx.get(ref)).exists()) return 'already there';
    tx.set(ref, visit('asha', 'Asha'));
    tx.set(doc(ref, 'photo/full'), photo('asha'));
    return 'stored';
  });
  if (await assertSucceeds(send()) !== 'stored') throw new Error('first send');
  if (await assertSucceeds(send()) !== 'already there') throw new Error('second send');
});

test('a stored visit and its photo can\'t be changed or removed by the agent', async () => {
  const db = as('asha');
  await assertFails(updateDoc(doc(db, 'companies/acme/visits/v1'), { outcome: 'NO_ORDER' }));
  await assertFails(setDoc(doc(db, 'companies/acme/visits/v1/photo/full'), photo('asha')));
  await assertFails(deleteDoc(doc(db, 'companies/acme/visits/v1')));
  await assertFails(updateDoc(doc(as('owner'), 'companies/acme/visits/v1'), { note: 'edited' }));
});

test('an agent can\'t log a visit as someone else, elsewhere, or with a made-up arrival time', async () => {
  const db = as('asha');
  await assertFails(sendVisit(db, 'acme', 'x1', visit('ben', 'Ben')));
  await assertFails(sendVisit(db, 'acme', 'x2', visit('asha', 'Somebody Else')));
  await assertFails(sendVisit(db, 'other', 'x3', visit('asha', 'Asha')));
  await assertFails(sendVisit(db, 'acme', 'x4', visit('asha', 'Asha', { receivedAt: Timestamp.fromMillis(0) })));
  await assertFails(sendVisit(db, 'acme', 'x5', visit('asha', 'Asha', { outcome: 'WHATEVER' })));
  await assertFails(sendVisit(db, 'acme', 'x6', visit('asha', 'Asha', { lat: 200 })));
  await assertFails(sendVisit(db, 'acme', 'x7', visit('asha', 'Asha', { extra: 1 })));
});

test('a photo can\'t be added without its visit', async () => {
  await assertFails(setDoc(doc(as('asha'), 'companies/acme/visits/nope/photo/full'), photo('asha')));
});

test('only the company\'s owner can put an agent on the team', async () => {
  const eve = person('Eve', 'eve', 'agent', 'acme');
  await assertFails(setDoc(doc(as('eve'), 'users/eve'), eve)); // by herself
  await assertFails(setDoc(doc(as('asha'), 'users/eve'), eve)); // by an agent
  await assertFails(setDoc(doc(as('rival'), 'users/eve'), eve)); // by another company's owner
  await assertSucceeds(getDoc(doc(as('owner'), 'users/eve')));
  await assertSucceeds(setDoc(doc(as('owner'), 'users/eve'), eve));
  await assertFails(getDoc(doc(as('rival'), 'users/eve')));
});

test('an owner can only add agents, on their own team, and can\'t take them from another', async () => {
  const db = as('owner');
  await assertFails(setDoc(doc(db, 'users/eve'), person('Eve', 'eve', 'owner', 'acme')));
  await assertFails(setDoc(doc(db, 'users/eve'), person('Eve', 'eve', 'agent', 'other')));
  await assertFails(setDoc(doc(db, 'users/eve'), person('Eve', 'eve', 'agent', 'acme', { extra: 1 })));
  await assertFails(setDoc(doc(as('rival'), 'users/asha'), person('Asha', 'asha', 'agent', 'other')));
  await assertFails(setDoc(doc(as('rival'), 'users/owner'), person('Olive Owner', 'owner', 'agent', 'other')));
});

test('someone who signs up can start a company, but not take over an existing one', async () => {
  await assertFails(setDoc(doc(as('eve'), 'users/eve'), person('Eve', 'eve', 'owner', 'acme')));
  await assertFails(updateDoc(doc(as('eve'), 'companies/acme'), { ownerId: 'eve' }));
  await assertFails(updateDoc(doc(as('owner'), 'companies/acme'), { ownerId: 'ben' }));
  await assertSucceeds(startCompany('eve', 'eves'));
});

test('nobody can promote themselves, change company, or let themselves back in', async () => {
  const mine = doc(as('asha'), 'users/asha');
  await assertFails(updateDoc(mine, { role: 'owner' }));
  await assertFails(updateDoc(mine, { companyId: 'other' }));
  await assertSucceeds(updateDoc(doc(as('owner'), 'users/asha'), { active: false }));
  await assertFails(updateDoc(mine, { active: true }));
  await assertFails(updateDoc(doc(as('owner'), 'users/ben'), { role: 'owner' }));
  await assertFails(updateDoc(doc(as('rival'), 'users/ben'), { active: false }));
});

test('a removed agent can neither read nor send, until let back in', async () => {
  await updateDoc(doc(as('owner'), 'users/asha'), { active: false });
  const own = query(collection(as('asha'), 'companies/acme/visits'), where('agentId', '==', 'asha'));
  await assertFails(getDocs(own));
  await assertFails(sendVisit(as('asha'), 'acme', 'v3', visit('asha', 'Asha')));
  await updateDoc(doc(as('owner'), 'users/asha'), { active: true });
  await assertSucceeds(sendVisit(as('asha'), 'acme', 'v3', visit('asha', 'Asha')));
});

test('a shop is added by its first visit, and only the owner can move or delete it', async () => {
  const shop = { name: 'Verma Stores', lat: 28.6, lng: 77.2, createdBy: 'asha', createdAt: serverTimestamp() };
  const ref = doc(as('asha'), 'companies/acme/shops/shop1');
  await assertSucceeds(setDoc(ref, shop));
  await assertFails(updateDoc(ref, { lat: 10, lng: 10 }));
  await assertFails(deleteDoc(ref));
  await assertSucceeds(getDoc(doc(as('ben'), 'companies/acme/shops/shop1')));
  await assertSucceeds(updateDoc(doc(as('owner'), 'companies/acme/shops/shop1'), { lat: 28.7, lng: 77.3 }));
  await assertSucceeds(setDoc(doc(as('owner'), 'companies/acme/shops/shop2'), {
    name: 'No Place Yet', createdBy: 'owner', createdAt: serverTimestamp(),
  }));
  await assertSucceeds(deleteDoc(doc(as('owner'), 'companies/acme/shops/shop1')));
});

test('an owner can delete their company and everything in it', async () => {
  const db = as('owner');
  const contents = writeBatch(db);
  contents.delete(doc(db, 'companies/acme/visits/v1/photo/full'));
  contents.delete(doc(db, 'companies/acme/visits/v1/photo/thumb'));
  contents.delete(doc(db, 'companies/acme/visits/v1'));
  contents.delete(doc(db, 'users/asha'));
  contents.delete(doc(db, 'users/ben'));
  await assertSucceeds(contents.commit());
  const rest = writeBatch(db);
  rest.delete(doc(db, 'companies/acme'));
  rest.delete(doc(db, 'users/owner'));
  await assertSucceeds(rest.commit());
});

test('an agent can delete their own account, and nobody else\'s', async () => {
  await assertFails(deleteDoc(doc(as('asha'), 'users/ben')));
  await assertFails(deleteDoc(doc(as('asha'), 'users/owner')));
  await assertSucceeds(deleteDoc(doc(as('asha'), 'users/asha')));
});

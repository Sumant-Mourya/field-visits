// Tells every phone about a new version of the app, by adding a document to `updates` in Firestore.
//
//   node publish-update.js --notes "Faster map. Fixes the report totals."
//
// Run it when you send the version to Google Play. Each phone asks Play first, and says nothing
// until Play has the version for it, compulsory or not. It is optional until you change the word
// `update` in the document to `compulsory`, or add --compulsory here.
//
//   --notes "..."       what's new, shown to people
//   --compulsory        nobody can go on without it
//   --link https://...  where to get it, if that isn't Google Play. Phones don't check it, so it has
//                       to work already
//   --yes               don't ask first
//
// The version comes from app/build.gradle.kts and the project from firebase.properties. It uses the
// Firebase CLI's sign-in (`firebase login`), so there is no key to keep.
import { execSync } from 'node:child_process';
import { readFileSync } from 'node:fs';
import { createRequire } from 'node:module';
import { join } from 'node:path';
import { createInterface } from 'node:readline/promises';
import { parseArgs } from 'node:util';

const { values: options } = parseArgs({
  options: {
    notes: { type: 'string', default: '' },
    compulsory: { type: 'boolean', default: false },
    link: { type: 'string' },
    yes: { type: 'boolean', default: false },
  },
});

const emulator = process.env.FIRESTORE_EMULATOR_HOST;
const project = emulator
  ? process.env.PUBLISH_TO ?? 'demo-field-visits'
  : find('../firebase.properties', /^projectId=(.+)$/m, 'projectId');
const versionCode = find('../app/build.gradle.kts', /versionCode = (\d+)/, 'versionCode');
const versionName = find('../app/build.gradle.kts', /versionName = "([^"]+)"/, 'versionName');
const word = options.compulsory ? 'compulsory' : 'optional';

if (options.link && !options.link.startsWith('https://')) stop('The link has to start with https://');

console.log(`Version ${versionName} (${versionCode}), ${word}, in ${project}${emulator ? ' on the emulator' : ''}`);
console.log(`What's new: ${options.notes || '(nothing written)'}`);
if (!options.yes) {
  const ask = createInterface({ input: process.stdin, output: process.stdout });
  const answer = await ask.question(
    options.link ? `Does ${options.link} already give people ${versionName}? (y/n) ` : 'Publish it? (y/n) ');
  ask.close();
  if (!/^y/i.test(answer.trim())) stop('Nothing was published.');
}

const text = (value) => ({ stringValue: value });
const fields = {
  versionCode: { integerValue: versionCode },
  update: text(word),
  notes: text(options.notes),
  publishedAt: { timestampValue: new Date().toISOString() },
  ...(options.link && { link: text(options.link) }),
};
const path = `/projects/${project}/databases/(default)/documents/updates?documentId=${encodeURIComponent(versionName)}`;
const status = emulator ? await sendToEmulator() : await sendAsCliUser();

if (status === 409) stop(`${versionName} is published already. To change it, edit its document in the Firebase console.`);
if (status !== 200) stop(`Firestore answered ${status}. Nothing was published.`);
console.log(`Published. ${options.link ? 'Older versions ask for it from now on.' : 'Older versions ask for it once Google Play has it for their phone.'}`);
if (!emulator) {
  console.log(`To make it compulsory later, change the word "optional" to "compulsory" here:`);
  console.log(`https://console.firebase.google.com/project/${project}/firestore/data/~2Fupdates~2F${versionName}`);
}

async function sendToEmulator() {
  const response = await fetch(`http://${emulator}/v1${path}`, {
    method: 'POST',
    headers: { Authorization: 'Bearer owner', 'Content-Type': 'application/json' },
    body: JSON.stringify({ fields }),
  });
  return response.status;
}

async function sendAsCliUser() {
  // The CLI has no command for writing a document, so this borrows its sign-in and its client.
  const cli = join(execSync('npm root -g', { encoding: 'utf8' }).trim(), 'firebase-tools', 'lib');
  const require = createRequire(import.meta.url);
  const { getGlobalDefaultAccount, setActiveAccount } = require(join(cli, 'auth.js'));
  const { requireAuth } = require(join(cli, 'requireAuth.js'));
  const { Client } = require(join(cli, 'apiv2.js'));
  const login = { project };
  const account = getGlobalDefaultAccount();
  if (account) setActiveAccount(login, account);
  await requireAuth(login);
  const firestore = new Client({ urlPrefix: 'https://firestore.googleapis.com', apiVersion: 'v1' });
  const response = await firestore.post(path, { fields }, { resolveOnHTTPError: true });
  return response.status;
}

function find(file, pattern, name) {
  try {
    return readFileSync(new URL(file, import.meta.url), 'utf8').match(pattern)[1].trim();
  } catch {
    return stop(`No ${name} in ${file.replace('../', '')}`);
  }
}

function stop(message) {
  console.error(message);
  process.exit(1);
}

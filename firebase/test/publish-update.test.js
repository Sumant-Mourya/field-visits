// Checks publish-update.js against the Firestore emulator, in a project of its own.
import assert from 'node:assert/strict';
import { spawnSync } from 'node:child_process';
import { readFileSync } from 'node:fs';
import { beforeEach, test } from 'node:test';

const PROJECT = 'demo-publish-update';
const host = process.env.FIRESTORE_EMULATOR_HOST;
const documents = `projects/${PROJECT}/databases/(default)/documents`;
const gradle = readFileSync(new URL('../../app/build.gradle.kts', import.meta.url), 'utf8');
const versionCode = gradle.match(/versionCode = (\d+)/)[1];
const versionName = gradle.match(/versionName = "([^"]+)"/)[1];

beforeEach(() => fetch(`http://${host}/emulator/v1/${documents}`, { method: 'DELETE' }));

const publish = (args, input) => spawnSync(process.execPath, ['publish-update.js', ...args], {
  cwd: new URL('..', import.meta.url), env: { ...process.env, PUBLISH_TO: PROJECT }, encoding: 'utf8', input,
});

async function published() {
  const response = await fetch(`http://${host}/v1/${documents}/updates`, { headers: { Authorization: 'Bearer owner' } });
  return (await response.json()).documents ?? [];
}

test('adds the version from the build file, optional unless told otherwise', async () => {
  assert.equal(publish(['--yes', '--notes', 'Faster map']).status, 0);
  const [update, ...others] = await published();
  assert.equal(others.length, 0);
  assert.ok(update.name.endsWith(`/updates/${versionName}`));
  assert.deepEqual(update.fields.versionCode, { integerValue: versionCode });
  assert.deepEqual(update.fields.update, { stringValue: 'optional' });
  assert.deepEqual(update.fields.notes, { stringValue: 'Faster map' });
  assert.equal(update.fields.link, undefined);
});

test('can be compulsory from the start, with a link of its own', async () => {
  assert.equal(publish(['--yes', '--compulsory', '--link', 'https://example.com/app.apk']).status, 0);
  const [{ fields }] = await published();
  assert.deepEqual(fields.update, { stringValue: 'compulsory' });
  assert.deepEqual(fields.link, { stringValue: 'https://example.com/app.apk' });
});

test('publishing again leaves the document as it is', async () => {
  publish(['--yes', '--compulsory']);
  const again = publish(['--yes']);
  assert.equal(again.status, 1);
  assert.match(again.stderr, /published already/);
  assert.deepEqual((await published())[0].fields.update, { stringValue: 'compulsory' });
});

test('publishes nothing without a yes, or with a link that isn\'t safe', async () => {
  assert.equal(publish([], 'n\n').status, 1);
  assert.equal(publish(['--yes', '--link', 'http://example.com']).status, 1);
  assert.deepEqual(await published(), []);
});

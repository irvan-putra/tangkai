const assert = require('node:assert/strict');
const fs = require('node:fs');
const path = require('node:path');

const file = path.join(path.resolve(__dirname, '..'), 'feed/index.txt');
const raw = fs.readFileSync(file, 'utf8');
const envelope = JSON.parse(raw);

assert.deepEqual(Object.keys(envelope).sort(), ['cipher', 'data', 'kdf', 'v'], 'envelope fields');
assert.equal(envelope.v, 1);
assert.equal(envelope.kdf.name, 'PBKDF2-SHA-256');
assert.ok(envelope.kdf.iterations >= 310000, 'PBKDF2 rounds');
assert.ok(envelope.kdf.salt.length >= 20, 'salt present');
assert.equal(envelope.cipher.name, 'AES-GCM');
assert.equal(envelope.cipher.tagLength, 128);
assert.ok(envelope.cipher.iv.length >= 12, 'IV present');
assert.ok(envelope.data.length > 1000, 'ciphertext present');

for (const marker of ['children', 'status', 'mind map', 'thread', 'Irvan']) {
    assert.ok(!raw.includes(marker), `no readable text in the payload: ${marker}`);
}

const site = path.resolve(__dirname, '..');
assert.ok(!fs.existsSync(path.join(site, 'simpul')), 'the old simpul path is gone');
assert.ok(!fs.existsSync(path.join(site, 'locked')), 'the old locked page is gone');
assert.ok(!fs.existsSync(path.join(site, 'feed/index.html')), 'nothing in feed/ renders as a page');

console.log('PASS feed: sealed envelope (310k PBKDF2 rounds, AES-256-GCM), no readable text, no page under feed/');

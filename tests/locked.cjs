const assert = require('node:assert/strict');
const fs = require('node:fs');
const path = require('node:path');
const root = path.resolve(__dirname, '..');

(async () => {
    const mod = await import(path.join(root, 'locked/crypto.js'));

    const sample = await mod.encryptText('{"a":1}', 'a test passphrase', { iterations: 1000 });
    assert.equal(await mod.decryptEnvelope(sample, 'a test passphrase'), '{"a":1}', 'round trip');
    await assert.rejects(() => mod.decryptEnvelope(sample, 'another passphrase'), 'wrong passphrase must fail');

    const shipped = JSON.parse(fs.readFileSync(path.join(root, 'locked/data.bin'), 'utf8'));
    assert.deepEqual(Object.keys(shipped).sort(), ['cipher', 'data', 'kdf', 'v']);
    assert.equal(shipped.v, 1);
    assert.equal(shipped.kdf.name, 'PBKDF2-SHA-256');
    assert.ok(shipped.kdf.iterations >= 310000, 'PBKDF2 rounds');
    assert.equal(shipped.cipher.name, 'AES-GCM');
    assert.equal(shipped.cipher.tagLength, 128);
    assert.ok(shipped.data.length > 1000, 'ciphertext present');
    await assert.rejects(() => mod.decryptEnvelope(shipped, 'not the passphrase'), 'shipped file must fail closed');

    const blob = fs.readFileSync(path.join(root, 'locked/data.bin'), 'utf8');
    for (const marker of ['children', 'status', 'Irvan', 'mind map', 'thread']) {
        assert.ok(!blob.includes(marker), `no readable text in the shipped file: ${marker}`);
    }

    const page = fs.readFileSync(path.join(root, 'locked/index.html'), 'utf8');
    assert.match(page, /<title>tangkai<\/title>/);
    assert.ok(!/mind map/i.test(page), 'the page title and chrome do not describe what is sealed');

    console.log('PASS locked: AES-GCM round trip, wrong passphrase fails closed, 310k PBKDF2 rounds, no readable text in the page or the sealed file');
})().catch((error) => {
    console.error(error);
    process.exitCode = 1;
});

const assert = require('node:assert/strict');
const fs = require('node:fs');
const path = require('node:path');

const site = path.resolve(__dirname, '..');
const file = path.join(site, 'pages-base/feed/index.txt');
const raw = fs.readFileSync(file, 'utf8').trim();

const awaiting = raw === 'IFW0.awaiting-pairing';
assert.ok(awaiting || /^IFW1\.[A-Za-z0-9_-]{40,}$/.test(raw), 'one payload line, placeholder or IFW1');
assert.ok(!raw.includes('\n'), 'the file holds a single line');
assert.ok(raw.length < 4 * 1024 * 1024, 'within the app body limit');

for (const marker of ['"map"', '"notes"', 'children', 'Irvan', 'mind map']) {
    assert.ok(!raw.includes(marker), `no readable text in the payload: ${marker}`);
}

assert.ok(!fs.existsSync(path.join(site, 'simpul')), 'the old simpul path is gone');
assert.ok(!fs.existsSync(path.join(site, 'locked')), 'the old locked page is gone');
assert.ok(!fs.existsSync(path.join(site, 'pages-base/feed/index.html')), 'nothing under feed/ renders as a page');

console.log(`PASS feed: ${awaiting ? 'awaiting-pairing placeholder' : 'one IFW1 payload'}, no readable text, no page under feed/`);

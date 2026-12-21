import { decryptEnvelope } from './crypto.js';

const NS = 'http://www.w3.org/2000/svg';
const $ = (s) => document.querySelector(s);
const PALETTE = ['#4f9181', '#c07a52', '#6f8fb8', '#a87fa8', '#8f9a5f'];
const ROOT_COLOR = '#3e7c6d';
const DEPTH_W = [270, 252, 234, 218];

let viewport, svg, scene, nodesLayer, edgesLayer;
let laid = [];
let links = [];
let areas = [];
let x = 0;
let y = 0;
let scale = 1;
let minScale = 0.05;
let dragDistance = 0;
const pointers = new Map();
let lastGesture = null;

const el = (tag, attrs = {}, text) => {
    const node = document.createElementNS(NS, tag);
    for (const [k, v] of Object.entries(attrs)) node.setAttribute(k, v);
    if (text !== undefined) node.textContent = text;
    return node;
};

function tintOf(hex) {
    const n = parseInt(hex.slice(1), 16);
    const mix = (c) => Math.round(c + (255 - c) * 0.88);
    return '#' + [(n >> 16) & 255, (n >> 8) & 255, n & 255].map(mix).map((c) => c.toString(16).padStart(2, '0')).join('');
}

function wrap(text, max) {
    const words = String(text).split(' ');
    const lines = [];
    let line = '';
    for (const word of words) {
        if (!line) line = word;
        else if ((line + ' ' + word).length <= max) line += ' ' + word;
        else { lines.push(line); line = word; }
    }
    if (line) lines.push(line);
    return lines;
}

const measurer = document.createElement('canvas').getContext('2d');
const TITLE_FONT = '600 16px Arial,Helvetica,sans-serif';
const DESC_FONT = '12px Arial,Helvetica,sans-serif';

function wrapMeasured(text, maxWidth, font) {
    measurer.font = font;
    const words = String(text).split(' ');
    const lines = [];
    let line = '';
    for (const word of words) {
        const candidate = line ? line + ' ' + word : word;
        if (!line || measurer.measureText(candidate).width <= maxWidth) line = candidate;
        else { lines.push(line); line = word; }
    }
    if (line) lines.push(line);
    return lines;
}

function polar(r, deg) {
    const a = (deg * Math.PI) / 180;
    return { x: r * Math.cos(a), y: r * Math.sin(a) };
}

function weight(node) {
    return node.children?.length ? node.children.reduce((sum, child) => sum + weight(child), 0) : 1;
}

function countDepth(node, depth, counts) {
    counts[depth] = (counts[depth] || 0) + 1;
    (node.children || []).forEach((child) => countDepth(child, depth + 1, counts));
    return counts;
}

function layout(root) {
    const counts = countDepth(root, 0, {});
    const radii = [0];
    // Pieces sit on three staggered rings so the outermost band stays readable.
    const perRing = Math.max(1, Math.ceil((counts[3] || 1) / 3));
    radii[1] = Math.max(560, ((counts[1] || 1) * (DEPTH_W[1] + 16)) / (2 * Math.PI));
    radii[2] = Math.max(radii[1] + 480, ((counts[2] || 1) * (DEPTH_W[2] + 16)) / (2 * Math.PI));
    radii[3] = Math.max(radii[2] + 420, (perRing * (DEPTH_W[3] + 16)) / (2 * Math.PI));

    const stagger = [1, 1.2, 1.4];
    const ringFor = (depth, index) => (depth === 3 ? radii[3] * stagger[index % stagger.length] : radii[depth]);

    const metrics = new Map();
    const measure = (node, depth) => {
        const w = DEPTH_W[depth];
        const nameLines = wrapMeasured(node.name, w - 20, TITLE_FONT);
        const statusLines = node.status ? wrapMeasured(node.status, w - 16, DESC_FONT) : [];
        const top = node.emoji ? 62 : 31;
        const nameLast = top + (nameLines.length - 1) * 19;
        const statusLast = statusLines.length ? nameLast + 19 + (statusLines.length - 1) * 15.5 : nameLast + 5;
        const h = Math.max(statusLast + 16, node.emoji ? 52 : 0);
        metrics.set(node, { w, h, nameLines, statusLines, top });
        (node.children || []).forEach((child) => measure(child, depth + 1));
    };
    measure(root, 0);

    // Each card needs a minimum slice of the circle, and a subtree needs room for its children.
    // Grow the rings until the whole tree fits inside 360 degrees.
    const minAngle = (node, radius) => {
        const m = metrics.get(node);
        return (Math.hypot(m.w + 14, m.h + 14) / radius) * (180 / Math.PI);
    };
    const need = new Map();
    const ringGroups = (children) => {
        const groups = new Map();
        children.forEach((child, i) => {
            const key = i % stagger.length;
            if (!groups.has(key)) groups.set(key, []);
            groups.get(key).push([child, i]);
        });
        return groups;
    };
    const requirement = (node, depth, index) => {
        const own = depth === 0 ? 0 : minAngle(node, ringFor(depth, index));
        const children = node.children || [];
        let kids = 0;
        if (children.length) {
            if (depth === 2) {
                for (const list of ringGroups(children).values()) {
                    kids = Math.max(kids, list.reduce((sum, [child, i]) => sum + requirement(child, depth + 1, i), 0));
                }
            } else {
                kids = children.reduce((sum, child, i) => sum + requirement(child, depth + 1, i), 0);
            }
        }
        const value = Math.max(own, kids);
        need.set(node, value);
        return value;
    };
    for (let pass = 0; pass < 120; pass++) {
        need.clear();
        const total = (root.children || []).reduce((sum, child, i) => sum + requirement(child, 1, i), 0);
        if (total <= 356) break;
        for (let d = 1; d <= 3; d++) radii[d] *= 1.05;
    }

    const make = (node, pos, depth, color, areaKey) => {
        const m = metrics.get(node);
        const item = { node, x: pos.x, y: pos.y, depth, color, w: m.w, h: m.h, top: m.top, nameLines: m.nameLines, statusLines: m.statusLines, areaKey };
        laid.push(item);
        return item;
    };

    const placeChildren = (parentItem, a0, a1, depth, color, areaKey) => {
        const children = parentItem.node.children || [];
        if (!children.length) return;
        const groups = depth === 2 ? ringGroups(children) : new Map([[0, children.map((child, i) => [child, i])]]);
        for (const list of groups.values()) {
            const total = list.reduce((sum, [child]) => sum + (need.get(child) || 1), 0);
            let cursor = a0;
            for (const [child, i] of list) {
                const span = ((a1 - a0) * (need.get(child) || 1)) / total;
                const childColor = depth === 0 ? PALETTE[i % PALETTE.length] : color;
                const item = place(child, cursor, cursor + span, depth + 1, childColor, areaKey, i);
                links.push([parentItem, item, childColor]);
                cursor += span;
            }
        }
    };

    const place = (node, a0, a1, depth, color, areaKey, index) => {
        const mid = (a0 + a1) / 2;
        const own = depth === 1 ? node.key : areaKey;
        const radius = depth === 0 ? 0 : ringFor(depth, index);
        const item = make(node, depth === 0 ? { x: 0, y: 0 } : polar(radius, mid), depth, color, own);
        placeChildren(item, a0, a1, depth, color, own);
        return item;
    };

    place(root, -90, 270, 0, ROOT_COLOR, null, 0);
    areas = (root.children || []).map((child, i) => ({ key: child.key, name: child.name, color: PALETTE[i % PALETTE.length] }));
}

function render() {
    scene.setAttribute('transform', `translate(${x} ${y}) scale(${scale})`);
    $('#zoom').textContent = `${Math.round(scale * 100)}%`;
    viewport.dataset.scale = scale;
}

function bounds(list) {
    return {
        left: Math.min(...list.map((n) => n.x - n.w / 2)),
        right: Math.max(...list.map((n) => n.x + n.w / 2)),
        top: Math.min(...list.map((n) => n.y - n.h / 2)),
        bottom: Math.max(...list.map((n) => n.y + n.h / 2)),
    };
}

function fit(list = laid) {
    if (!list.length) return;
    const b = bounds(list);
    const padding = 38;
    const fitScale = Math.min(
        (viewport.clientWidth - padding) / Math.max(1, b.right - b.left),
        (viewport.clientHeight - padding) / Math.max(1, b.bottom - b.top),
        1
    );
    scale = Math.max(fitScale, 0.02);
    if (list === laid) minScale = scale * 0.65;
    x = viewport.clientWidth / 2 - ((b.left + b.right) / 2) * scale;
    y = viewport.clientHeight / 2 - ((b.top + b.bottom) / 2) * scale;
    render();
}

function zoom(factor, cx = viewport.clientWidth / 2, cy = viewport.clientHeight / 2) {
    const next = Math.max(minScale, Math.min(2.5, scale * factor));
    const ratio = next / scale;
    x = cx - (cx - x) * ratio;
    y = cy - (cy - y) * ratio;
    scale = next;
    render();
}

function centerOn(item, target = Math.max(scale, 1)) {
    scale = Math.max(minScale, Math.min(2.5, target));
    x = viewport.clientWidth / 2 - item.x * scale;
    y = viewport.clientHeight / 2 - item.y * scale;
    render();
}

function focus(key) {
    $('#branch').value = key;
    if (key === 'all') { fit(); return; }
    const area = laid.find((n) => n.depth === 1 && n.node.key === key);
    if (!area) { fit(); return; }
    for (const item of laid) {
        const on = key === 'all' || item.areaKey === key || item.depth === 0;
        if (item.group) item.group.style.opacity = on ? '1' : '0.12';
    }
    fit(laid.filter((n) => n.areaKey === key && n.depth <= 2));
}

function buildMap(root) {
    layout(root);
    nodesLayer.replaceChildren();
    edgesLayer.replaceChildren();

    const defs = el('defs');
    defs.innerHTML = '<filter id="shadow" x="-10%" y="-15%" width="120%" height="135%"><feDropShadow dx="0" dy="2" stdDeviation="3" flood-color="#655c4f" flood-opacity=".04"/></filter>';
    svg.prepend(defs);

    const boundary = (a, b) => {
        const dx = b.x - a.x;
        const dy = b.y - a.y;
        const f = Math.min((a.w / 2) / Math.abs(dx || 0.001), (a.h / 2) / Math.abs(dy || 0.001));
        return { x: a.x + dx * f, y: a.y + dy * f };
    };

    for (const [a, b, color] of links) {
        const s = boundary(a, b);
        const e = boundary(b, a);
        const dx = e.x - s.x;
        const dy = e.y - s.y;
        edgesLayer.append(el('path', {
            d: `M ${s.x} ${s.y} C ${s.x + dx * 0.5} ${s.y + dy * 0.12}, ${e.x - dx * 0.5} ${e.y - dy * 0.12}, ${e.x} ${e.y}`,
            stroke: color,
            class: 'edge',
        }));
    }

    for (const item of laid) {
        const group = el('g', { class: 'node', transform: `translate(${item.x - item.w / 2} ${item.y - item.h / 2})`, 'data-key': item.node.key });
        group.append(el('rect', { width: item.w, height: item.h, rx: 7, fill: tintOf(item.color), stroke: item.color }));
        const top = item.top;
        if (item.node.emoji) {
            group.append(el('text', { x: item.w / 2, y: 34, 'text-anchor': 'middle', class: 'node-icon' }, item.node.emoji));
        }
        item.nameLines.forEach((line, i) => {
            group.append(el('text', { x: item.w / 2, y: top + i * 19, 'text-anchor': 'middle', class: 'node-title' }, line));
        });
        const statusTop = top + (item.nameLines.length - 1) * 19 + 19;
        item.statusLines.forEach((line, i) => {
            group.append(el('text', { x: item.w / 2, y: statusTop + i * 15.5, 'text-anchor': 'middle', class: 'node-desc' }, line));
        });
        item.group = group;
        group.addEventListener('click', () => {
            if (dragDistance < 8) centerOn(item, Math.max(scale, 0.85));
        });
        nodesLayer.append(group);
    }
}

function wireMap() {
    viewport.addEventListener('wheel', (event) => {
        event.preventDefault();
        const rect = viewport.getBoundingClientRect();
        zoom(Math.exp(-event.deltaY * 0.002), event.clientX - rect.left, event.clientY - rect.top);
    }, { passive: false });

    const gesture = () => {
        const points = [...pointers.values()];
        return {
            cx: points.reduce((s, p) => s + p.x, 0) / points.length,
            cy: points.reduce((s, p) => s + p.y, 0) / points.length,
            d: points.length > 1 ? Math.hypot(points[1].x - points[0].x, points[1].y - points[0].y) : 0,
        };
    };

    viewport.addEventListener('pointerdown', (event) => {
        if (event.pointerType === 'mouse' && event.button !== 0) return;
        viewport.setPointerCapture(event.pointerId);
        const rect = viewport.getBoundingClientRect();
        pointers.set(event.pointerId, { x: event.clientX - rect.left, y: event.clientY - rect.top });
        dragDistance = 0;
        lastGesture = gesture();
    });

    viewport.addEventListener('pointermove', (event) => {
        if (!pointers.has(event.pointerId)) return;
        const rect = viewport.getBoundingClientRect();
        pointers.set(event.pointerId, { x: event.clientX - rect.left, y: event.clientY - rect.top });
        const g = gesture();
        dragDistance += Math.hypot(g.cx - lastGesture.cx, g.cy - lastGesture.cy);
        x += g.cx - lastGesture.cx;
        y += g.cy - lastGesture.cy;
        if (g.d && lastGesture.d) zoom(g.d / lastGesture.d, g.cx, g.cy);
        else render();
        lastGesture = g;
    });

    for (const type of ['pointerup', 'pointercancel', 'lostpointercapture']) {
        viewport.addEventListener(type, (event) => {
            pointers.delete(event.pointerId);
            lastGesture = pointers.size ? gesture() : null;
        });
    }

    viewport.addEventListener('keydown', (event) => {
        const moves = { ArrowLeft: [60, 0], ArrowRight: [-60, 0], ArrowUp: [0, 60], ArrowDown: [0, -60] };
        if (moves[event.key]) {
            event.preventDefault();
            x += moves[event.key][0];
            y += moves[event.key][1];
            render();
        } else if (['+', '=', '-', '0'].includes(event.key)) {
            event.preventDefault();
            if (event.key === '0') fit();
            else zoom(event.key === '-' ? 1 / 1.4 : 1.4);
        }
    });

    $('#zoom-in').onclick = () => zoom(1.4);
    $('#zoom-out').onclick = () => zoom(1 / 1.4);
    $('#fit').onclick = () => focus('all');
    $('#read-size').onclick = () => centerOn(laid[0], 1);
    $('#branch').onchange = (event) => focus(event.target.value);
}

function buildChrome(data) {
    const header = document.createElement('section');
    header.className = 'intro';
    const eyebrow = document.createElement('p');
    eyebrow.className = 'eyebrow';
    eyebrow.textContent = 'PRIVATE';
    const h1 = document.createElement('h1');
    h1.textContent = data.header.title;
    const intro = document.createElement('p');
    intro.textContent = data.header.intro;
    const fact = document.createElement('p');
    fact.className = 'fact';
    fact.textContent = data.header.fact;
    header.append(eyebrow, h1, intro, fact);

    const nav = document.createElement('nav');
    nav.className = 'simpul-nav';
    for (const [href, label] of [['#map', 'The map'], ['#status', 'Where things stand'], ['#read', 'How you work'], ['#notes', 'Notes on you']]) {
        const link = document.createElement('a');
        link.href = href;
        link.textContent = label;
        nav.append(link);
    }

    const mapSection = document.createElement('section');
    mapSection.className = 'map-section';
    mapSection.id = 'map';
    mapSection.innerHTML = `
        <div class="map-heading"><h2>The map</h2><span id="count"></span></div>
        <div class="viewport" id="viewport" tabindex="0" role="application"
             aria-label="Mind map. Use arrow keys to pan, plus and minus to zoom, and zero to fit. Tap a card to read it.">
            <svg id="map-svg" xmlns="http://www.w3.org/2000/svg" aria-hidden="true"><g id="scene"><g id="edges"></g><g id="nodes"></g></g></svg>
            <div class="map-note">Drag to wander · pinch to explore · tap a card to read it</div>
            <output id="zoom" aria-live="polite">Fit</output>
        </div>
        <div class="toolbar" aria-label="Map controls">
            <button id="zoom-in" aria-label="Zoom in">+</button>
            <button id="zoom-out" aria-label="Zoom out">−</button>
            <button id="fit">Fit whole map</button>
            <button id="read-size">Reading size</button>
            <label class="jump">Explore a branch<select id="branch"></select></label>
        </div>
        <p class="hint"></p>`;

    const areasSection = document.createElement('section');
    areasSection.className = 'guide';
    areasSection.id = 'areas';
    const areasTitle = document.createElement('h2');
    areasTitle.textContent = 'Five areas';
    const cards = document.createElement('div');
    cards.className = 'branch-cards';
    areasSection.append(areasTitle, cards);

    const status = document.createElement('section');
    status.id = 'status';
    status.className = 'guide';
    const statusTitle = document.createElement('h2');
    statusTitle.textContent = 'Where things stand';
    const list = document.createElement('ol');
    list.className = 'rows';
    for (const row of data.stand || []) {
        const item = document.createElement('li');
        const head = document.createElement('div');
        head.className = 'row-head';
        const number = document.createElement('span');
        number.className = 'row-num';
        number.textContent = String(row.number);
        const name = document.createElement('strong');
        name.textContent = row.name;
        head.append(number, name);
        if (row.value) {
            const value = document.createElement('span');
            value.className = 'row-value';
            value.textContent = row.value;
            head.append(value);
        }
        const detail = document.createElement('p');
        detail.textContent = row.detail;
        item.append(head, detail);
        list.append(item);
    }
    status.append(statusTitle, list);

    const read = document.createElement('section');
    read.id = 'read';
    read.className = 'guide';
    const readTitle = document.createElement('h2');
    readTitle.textContent = 'How you work';
    const traits = document.createElement('dl');
    traits.className = 'traits';
    for (const trait of data.traits || []) {
        const block = document.createElement('div');
        const term = document.createElement('dt');
        term.textContent = trait.name;
        const def = document.createElement('dd');
        def.textContent = trait.detail;
        block.append(term, def);
        traits.append(block);
    }
    read.append(readTitle, traits);
    if (data.callout) {
        const callout = document.createElement('aside');
        callout.className = 'callout';
        const title = document.createElement('strong');
        title.textContent = data.callout.title;
        const body = document.createElement('p');
        body.textContent = data.callout.body;
        callout.append(title, body);
        read.append(callout);
    }

    const notes = document.createElement('section');
    notes.id = 'notes';
    notes.className = 'guide notes-section';
    const notesTitle = document.createElement('h2');
    notesTitle.textContent = data.notes.title;
    const notesIntro = document.createElement('p');
    notesIntro.className = 'notes-intro';
    notesIntro.textContent = data.notes.intro;
    notes.append(notesTitle, notesIntro);
    for (const section of data.notes.sections) {
        const article = document.createElement('article');
        article.className = 'note';
        const heading = document.createElement('h3');
        heading.textContent = section.title;
        article.append(heading);
        for (const block of section.blocks) {
            if (block.type === 'list') {
                const ul = document.createElement('ul');
                for (const entry of block.items) {
                    const li = document.createElement('li');
                    li.textContent = entry;
                    ul.append(li);
                }
                article.append(ul);
            } else {
                const p = document.createElement('p');
                p.textContent = block.text;
                article.append(p);
            }
        }
        notes.append(article);
    }

    const outline = document.createElement('details');
    outline.className = 'text-version';
    const summary = document.createElement('summary');
    summary.textContent = 'Read the whole map as text';
    const outlineBody = document.createElement('div');
    outlineBody.id = 'outline';
    for (const area of laid.filter((n) => n.depth === 1)) {
        const section = document.createElement('section');
        const heading = document.createElement('h3');
        heading.textContent = `${area.node.emoji || ''} ${area.node.name}`.trim();
        const ul = document.createElement('ul');
        for (const thread of area.node.children || []) {
            const li = document.createElement('li');
            const strong = document.createElement('strong');
            strong.textContent = thread.name;
            li.append(strong);
            if (thread.status) {
                const span = document.createElement('span');
                span.textContent = thread.status;
                li.append(span);
            }
            for (const piece of thread.children || []) {
                const span = document.createElement('span');
                span.textContent = `${piece.name}: ${piece.status || ''}`.trim();
                li.append(span);
            }
            ul.append(li);
        }
        section.append(heading, ul);
        outlineBody.append(section);
    }
    outline.append(summary, outlineBody);

    const closing = document.createElement('p');
    closing.className = 'closing';
    closing.textContent = data.closing;
    const footer = document.createElement('footer');
    const note = document.createElement('p');
    note.textContent = data.notes.closing;
    const link = document.createElement('a');
    link.href = '../';
    link.textContent = 'The example map';
    footer.append(note, link);

    mapSection.querySelector('.hint').textContent = data.caption || '';
    const content = $('#locked-content');
    content.append(header, nav, mapSection, areasSection, status, read, notes, outline, closing, footer);
    content.hidden = false;
}

async function open(passphrase) {
    const response = await fetch('data.bin', { cache: 'no-store' });
    if (!response.ok) throw new Error('data.bin is missing');
    const envelope = await response.json();
    const text = await decryptEnvelope(envelope, passphrase);
    const data = JSON.parse(text);

    $('#gate').hidden = true;
    buildChrome(data);

    viewport = $('#viewport');
    svg = $('#map-svg');
    scene = $('#scene');
    nodesLayer = $('#nodes');
    edgesLayer = $('#edges');

    buildMap(data.map);
    wireMap();

    const select = $('#branch');
    const all = document.createElement('option');
    all.value = 'all';
    all.textContent = `All ${areas.length} areas`;
    select.append(all);
    for (const area of areas) {
        const option = document.createElement('option');
        option.value = area.key;
        option.textContent = area.name;
        select.append(option);
    }

    const cards = $('#areas .branch-cards');
    for (const area of areas) {
        const item = laid.find((n) => n.depth === 1 && n.node.key === area.key);
        const button = document.createElement('button');
        button.className = 'branch-card';
        button.style.setProperty('--tint', tintOf(area.color));
        button.style.setProperty('--line', area.color);
        const icon = document.createElement('span');
        icon.textContent = item?.node.emoji || '';
        const title = document.createElement('strong');
        title.textContent = area.name;
        const desc = document.createElement('small');
        desc.textContent = item?.node.status || '';
        button.append(icon, title, desc);
        button.onclick = () => {
            focus(area.key);
            viewport.scrollIntoView({ behavior: matchMedia('(prefers-reduced-motion: reduce)').matches ? 'instant' : 'smooth', block: 'center' });
        };
        cards.append(button);
    }
    $('#count').textContent = `${areas.length} areas · ${laid.filter((n) => n.depth === 2).length} threads · ${laid.length} cards`;

    new ResizeObserver(() => focus($('#branch').value || 'all')).observe(viewport);
    fit();

    window.simpulState = () => ({
        scale,
        x,
        y,
        nodes: laid.map(({ node, x: nx, y: ny, w, h }) => ({ id: node.key, x: nx, y: ny, w, h })),
        connections: links.length,
    });
    document.body.classList.add('opened');
}

const form = $('#unlock');
const note = $('#gate-note');
form.addEventListener('submit', async (event) => {
    event.preventDefault();
    const button = $('#go');
    const passphrase = $('#pass').value;
    if (!passphrase) return;
    button.disabled = true;
    note.textContent = 'Opening…';
    try {
        await open(passphrase);
        note.textContent = '';
    } catch (error) {
        note.textContent = 'That passphrase did not open it.';
        button.disabled = false;
        $('#pass').select();
    }
});

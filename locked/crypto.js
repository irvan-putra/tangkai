// WebCrypto only. PBKDF2-SHA-256 stretches the passphrase into an AES-256-GCM key;
// AES-GCM seals the payload and authenticates it, so a wrong passphrase fails closed.
const ITERATIONS = 310000;
const AAD = 'simpul/1';
const te = new TextEncoder();
const td = new TextDecoder();

export const KDF_ITERATIONS = ITERATIONS;

export function toBase64(bytes) {
    let out = '';
    for (let i = 0; i < bytes.length; i += 0x8000) {
        out += String.fromCharCode.apply(null, bytes.subarray(i, i + 0x8000));
    }
    return btoa(out);
}

export function fromBase64(text) {
    const raw = atob(text);
    const bytes = new Uint8Array(raw.length);
    for (let i = 0; i < raw.length; i++) bytes[i] = raw.charCodeAt(i);
    return bytes;
}

async function deriveKey(passphrase, salt, iterations) {
    const base = await crypto.subtle.importKey('raw', te.encode(passphrase), 'PBKDF2', false, ['deriveKey']);
    return crypto.subtle.deriveKey(
        { name: 'PBKDF2', salt, iterations, hash: 'SHA-256' },
        base,
        { name: 'AES-GCM', length: 256 },
        false,
        ['encrypt', 'decrypt']
    );
}

export async function decryptEnvelope(envelope, passphrase) {
    if (!envelope || envelope.v !== 1 || !envelope.kdf || !envelope.cipher) {
        throw new Error('unsupported envelope');
    }
    const salt = fromBase64(envelope.kdf.salt);
    const iv = fromBase64(envelope.cipher.iv);
    const key = await deriveKey(passphrase, salt, envelope.kdf.iterations);
    const plain = await crypto.subtle.decrypt(
        { name: 'AES-GCM', iv, additionalData: te.encode(AAD), tagLength: 128 },
        key,
        fromBase64(envelope.data)
    );
    return td.decode(plain);
}

export async function encryptText(text, passphrase, options = {}) {
    const iterations = options.iterations || ITERATIONS;
    const salt = crypto.getRandomValues(new Uint8Array(16));
    const iv = crypto.getRandomValues(new Uint8Array(12));
    const key = await deriveKey(passphrase, salt, iterations);
    const sealed = await crypto.subtle.encrypt(
        { name: 'AES-GCM', iv, additionalData: te.encode(AAD), tagLength: 128 },
        key,
        te.encode(text)
    );
    return {
        v: 1,
        kdf: { name: 'PBKDF2-SHA-256', iterations, salt: toBase64(salt) },
        cipher: { name: 'AES-GCM', iv: toBase64(iv), tagLength: 128 },
        data: toBase64(new Uint8Array(sealed))
    };
}

// Run: APP_TOKEN=... GEMINI_KEYS=key1,key2 node server.js  (HTTPS hosting के पीछे चलाएँ)
const http = require('http');
const { APP_TOKEN, GEMINI_KEYS = '', PORT = 8080 } = process.env;
if (!APP_TOKEN || !GEMINI_KEYS) throw new Error('APP_TOKEN and GEMINI_KEYS required');
http.createServer((req, res) => {
  const end = (code, o) => { res.writeHead(code, { 'Content-Type': 'application/json' }); res.end(JSON.stringify(o)); };
  if (req.method !== 'POST' || req.url !== '/ask') return end(404, {});
  if (req.headers['x-app-token'] !== APP_TOKEN) return end(401, {});
  let raw = '';
  req.on('data', d => { raw += d; if (raw.length > 100000) req.destroy(); });
  req.on('end', async () => {
    try {
      const { model, body } = JSON.parse(raw);
      if (!/^[\w.-]+$/.test(model)) return end(400, {});
      for (const key of GEMINI_KEYS.split(',')) {
        const r = await fetch(`https://generativelanguage.googleapis.com/v1beta/models/${model}:generateContent`,
          { method: 'POST', headers: { 'x-goog-api-key': key, 'Content-Type': 'application/json' }, body: JSON.stringify(body) });
        if (!r.ok) continue;
        const j = await r.json();
        return end(200, { text: j.candidates[0].content.parts.map(p => p.text || '').join('') });
      }
      end(502, {});
    } catch { end(400, {}); }
  });
}).listen(PORT);

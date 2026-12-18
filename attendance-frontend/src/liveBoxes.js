// Combines the two live feeds into the rectangles drawn over the camera:
//   det  = fast detect-only result (about once a second): where the faces are right now
//   scan = full recognition result (slower): who they are
// A detected box takes the identity of the scan face it overlaps; a box with none is red ("not recognised").

const pct = (v) => `${Math.round(v * 100)}%`;

export function faceStyle(f) {
  if (!f) return { kind: 'bad', label: 'Not recognised' };
  if (f.matched) return { kind: '', label: `${f.name} ${pct(f.score)}` };
  if (f.flagged) return { kind: 'warn', label: f.flagReason === 'LOW_CONFIDENCE' ? `Review: ${f.name}? ${pct(f.score)}` : `Review: ${f.name} (seen twice)` };
  return { kind: 'bad', label: 'Not recognised' };
}

const frac = (b, w, h) => ({ x: b.x / w, y: b.y / h, w: b.w / w, h: b.h / h });

export function iou(a, b) {
  const x1 = Math.max(a.x, b.x); const y1 = Math.max(a.y, b.y);
  const x2 = Math.min(a.x + a.w, b.x + b.w); const y2 = Math.min(a.y + a.h, b.y + b.h);
  const inter = Math.max(0, x2 - x1) * Math.max(0, y2 - y1);
  const union = a.w * a.h + b.w * b.h - inter;
  return union > 0 ? inter / union : 0;
}

/** Returns [{ r: {x,y,w,h} as fractions, kind, label }]. */
export function mergeBoxes({ det, scan, scanFresh = true }) {
  const scanBoxes = (scan?.faces || []).map((f) => ({ f, r: frac(f.box, scan.imageWidth, scan.imageHeight), used: false }));
  const out = [];
  if (det) {
    for (const d of det.faces) {
      const r = frac(d, det.imageWidth, det.imageHeight);
      let best = null; let bestIou = 0.25;
      for (const s of scanBoxes) { const v = iou(r, s.r); if (v > bestIou) { bestIou = v; best = s; } }
      if (best) best.used = true;
      out.push({ r, ...faceStyle(best ? best.f : null) });
    }
    // faces the fast detector missed but the recognition scan found a moment ago
    if (scanFresh) for (const s of scanBoxes) if (!s.used) out.push({ r: s.r, ...faceStyle(s.f) });
  } else {
    for (const s of scanBoxes) out.push({ r: s.r, ...faceStyle(s.f) });
  }
  return out;
}

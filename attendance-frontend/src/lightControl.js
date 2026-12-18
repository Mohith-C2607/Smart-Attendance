// Automatic light adjustment at the camera.
// Digital brightening of the picture was tested with the face models and did not improve recognition (it mostly
// amplified noise), so the fix is where it helps: measure how bright the faces are and steer the camera's own
// exposure. Browsers expose this only on some cameras, so `supported` tells the UI what it can promise.

/** Mean brightness (0-255) of RGBA pixel data, over the given regions (fractions of the frame) or the whole frame. */
export function lumaOf(data, width, height, regions) {
  const mean = (x0, y0, x1, y1) => {
    let sum = 0; let n = 0;
    for (let y = y0; y < y1; y += 1) {
      for (let x = x0; x < x1; x += 1) {
        const i = (y * width + x) * 4;
        sum += 0.299 * data[i] + 0.587 * data[i + 1] + 0.114 * data[i + 2];
        n += 1;
      }
    }
    return { sum, n };
  };
  let total = 0; let count = 0;
  for (const r of regions || []) {
    const x0 = Math.max(0, Math.floor(r.x * width));
    const y0 = Math.max(0, Math.floor(r.y * height));
    const x1 = Math.min(width, Math.ceil((r.x + r.w) * width));
    const y1 = Math.min(height, Math.ceil((r.y + r.h) * height));
    if (x1 > x0 && y1 > y0) { const m = mean(x0, y0, x1, y1); total += m.sum; count += m.n; }
  }
  if (count === 0) { const m = mean(0, 0, width, height); total = m.sum; count = m.n; }
  return count ? total / count : 0;
}

export const lightStatus = (luma) => (luma < 85 ? 'dark' : luma > 185 ? 'bright' : 'ok');

/** The next exposure value to try, or null when the picture is already fine or the camera is at its limit. */
export function planExposure({ luma, current, min, max, step, target = 125, tolerance = 15 }) {
  const error = target - luma;
  if (Math.abs(error) <= tolerance) return null;
  const unit = step > 0 ? step : (max - min) / 20;
  const steps = Math.min(3, Math.max(1, Math.round(Math.abs(error) / 25)));
  const next = Math.min(max, Math.max(min, current + Math.sign(error) * steps * unit));
  return next === current ? null : next;
}

/** Wraps a MediaStreamTrack. Prefers exposureCompensation, falls back to brightness, otherwise `supported` is false. */
export function createExposureController(track) {
  const caps = (track && track.getCapabilities && track.getCapabilities()) || {};
  const key = 'exposureCompensation' in caps ? 'exposureCompensation' : ('brightness' in caps ? 'brightness' : null);
  const range = key ? caps[key] : null;

  const modes = {};
  if (Array.isArray(caps.exposureMode) && caps.exposureMode.includes('continuous')) modes.exposureMode = 'continuous';
  if (Array.isArray(caps.whiteBalanceMode) && caps.whiteBalanceMode.includes('continuous')) modes.whiteBalanceMode = 'continuous';
  if (Object.keys(modes).length && track.applyConstraints) track.applyConstraints({ advanced: [modes] }).catch(() => {});

  return {
    supported: Boolean(key && range),
    async adjust(luma) {
      if (!key || !range) return { changed: false };
      const settings = (track.getSettings && track.getSettings()) || {};
      const current = typeof settings[key] === 'number' ? settings[key] : Math.min(range.max, Math.max(range.min, 0));
      const next = planExposure({ luma, current, min: range.min, max: range.max, step: range.step });
      if (next === null) return { changed: false };
      await track.applyConstraints({ advanced: [{ [key]: next }] });
      return { changed: true, value: next };
    },
  };
}

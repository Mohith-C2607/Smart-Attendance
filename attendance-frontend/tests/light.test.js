import { describe, expect, it, vi } from 'vitest';
import { createExposureController, lightStatus, lumaOf, planExposure } from '../src/lightControl.js';
import { iou, mergeBoxes } from '../src/liveBoxes.js';

const frame = (w, h, fn) => { const d = new Uint8ClampedArray(w * h * 4); for (let y = 0; y < h; y++) for (let x = 0; x < w; x++) { const v = fn(x, y); const i = (y * w + x) * 4; d[i] = d[i + 1] = d[i + 2] = v; d[i + 3] = 255; } return d; };

describe('brightness measurement', () => {
  it('measures the whole frame, or only the face regions', () => {
    const data = frame(10, 10, (x) => (x < 5 ? 20 : 220));                  // left half dark, right half bright
    expect(Math.round(lumaOf(data, 10, 10, null))).toBe(120);
    expect(Math.round(lumaOf(data, 10, 10, [{ x: 0, y: 0, w: 0.5, h: 1 }]))).toBe(20);   // a dark face on the left
    expect(Math.round(lumaOf(data, 10, 10, [{ x: 0.5, y: 0, w: 0.5, h: 1 }]))).toBe(220);
    expect(Math.round(lumaOf(data, 10, 10, [{ x: 2, y: 2, w: 0.1, h: 0.1 }]))).toBe(120);  // region off-frame: falls back to the frame
  });
  it('classifies light', () => {
    expect([lightStatus(40), lightStatus(125), lightStatus(230)]).toEqual(['dark', 'ok', 'bright']);
  });
});

describe('exposure planning', () => {
  const cam = { min: -3, max: 3, step: 0.5 };
  it('does nothing when the light is already fine', () => {
    expect(planExposure({ luma: 120, current: 0, ...cam })).toBeNull();
  });
  it('raises exposure in the dark and lowers it when too bright', () => {
    expect(planExposure({ luma: 40, current: 0, ...cam })).toBeGreaterThan(0);
    expect(planExposure({ luma: 220, current: 0, ...cam })).toBeLessThan(0);
  });
  it('moves in limited steps and never past the camera range', () => {
    expect(planExposure({ luma: 5, current: 0, ...cam })).toBe(1.5);       // at most 3 steps of 0.5
    expect(planExposure({ luma: 5, current: 2.8, ...cam })).toBe(3);
    expect(planExposure({ luma: 5, current: 3, ...cam })).toBeNull();       // at the limit already
  });
});

describe('camera exposure controller', () => {
  const track = (caps, settings = {}) => ({
    getCapabilities: () => caps, getSettings: () => settings, applyConstraints: vi.fn(async () => {}),
  });
  it('steers exposureCompensation and switches on continuous modes', async () => {
    const t = track({ exposureCompensation: { min: -2, max: 2, step: 0.5 }, exposureMode: ['manual', 'continuous'] }, { exposureCompensation: 0 });
    const c = createExposureController(t);
    expect(c.supported).toBe(true);
    expect(t.applyConstraints).toHaveBeenCalledWith({ advanced: [{ exposureMode: 'continuous' }] });
    const r = await c.adjust(30);
    expect(r.changed).toBe(true);
    expect(t.applyConstraints).toHaveBeenLastCalledWith({ advanced: [{ exposureCompensation: r.value }] });
    expect(r.value).toBeGreaterThan(0);
  });
  it('falls back to brightness, and reports unsupported cameras honestly', async () => {
    expect(createExposureController(track({ brightness: { min: 0, max: 100, step: 1 } }, { brightness: 50 })).supported).toBe(true);
    const none = createExposureController(track({}));
    expect(none.supported).toBe(false);
    expect((await none.adjust(10)).changed).toBe(false);
  });
});

describe('live boxes: fast detection plus slower recognition', () => {
  const det = { imageWidth: 100, imageHeight: 100, faces: [{ x: 10, y: 10, w: 20, h: 20 }, { x: 60, y: 10, w: 20, h: 20 }] };
  const known = { box: { x: 11, y: 11, w: 20, h: 20 }, matched: true, flagged: false, name: 'Ravi', score: 0.71 };
  const scan = { imageWidth: 100, imageHeight: 100, faces: [known] };

  it('computes overlap', () => {
    expect(iou({ x: 0, y: 0, w: 1, h: 1 }, { x: 0, y: 0, w: 1, h: 1 })).toBe(1);
    expect(iou({ x: 0, y: 0, w: 1, h: 1 }, { x: 2, y: 2, w: 1, h: 1 })).toBe(0);
  });
  it('shows a recognised face green and an unidentified one red', () => {
    const b = mergeBoxes({ det, scan });
    expect(b).toHaveLength(2);
    expect(b[0]).toMatchObject({ kind: '', label: 'Ravi 71%' });
    expect(b[1]).toMatchObject({ kind: 'bad', label: 'Not recognised' });
  });
  it('follows the newest detection even when recognition is older', () => {
    const moved = { ...det, faces: [{ x: 12, y: 12, w: 20, h: 20 }] };
    expect(mergeBoxes({ det: moved, scan })[0].label).toBe('Ravi 71%');
    const gone = { ...det, faces: [{ x: 70, y: 70, w: 10, h: 10 }] };
    expect(mergeBoxes({ det: gone, scan, scanFresh: false })).toHaveLength(1);   // someone left: stale scan box is dropped
    expect(mergeBoxes({ det: gone, scan, scanFresh: false })[0].kind).toBe('bad');
  });
  it('keeps a recently recognised face the fast detector missed', () => {
    expect(mergeBoxes({ det: { ...det, faces: [] }, scan, scanFresh: true })).toHaveLength(1);
  });
  it('uses the scan alone for photos and uploads', () => {
    expect(mergeBoxes({ det: null, scan })).toHaveLength(1);
  });
});

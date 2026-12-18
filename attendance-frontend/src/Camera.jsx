import { forwardRef, useEffect, useImperativeHandle, useRef, useState } from 'react';
import { lumaOf } from './lightControl.js';

/**
 * Webcam preview. `ref.current.capture()` resolves { blob, width, height } (JPEG).
 * Children are rendered in an overlay layer that exactly covers the video, for AR boxes.
 */
const Camera = forwardRef(function Camera({ mirror = false, facing = 'user', children }, ref) {
  const video = useRef(null);
  const meter = useRef(null);
  const [error, setError] = useState('');
  const [ready, setReady] = useState(false);

  useEffect(() => {
    if (!navigator.mediaDevices?.getUserMedia) {
      setError('Camera is not available here (use https or localhost). You can upload photos instead.');
      return undefined;
    }
    let stream; let stopped = false;
    navigator.mediaDevices.getUserMedia({ video: { facingMode: { ideal: facing }, width: { ideal: 1920 }, height: { ideal: 1080 } }, audio: false })
      .then((s) => {
        if (stopped) { s.getTracks().forEach((t) => t.stop()); return; }
        stream = s;
        if (video.current) video.current.srcObject = s;
      })
      .catch(() => setError('Camera access was blocked or no camera was found. You can upload photos instead.'));
    return () => { stopped = true; stream?.getTracks().forEach((t) => t.stop()); };
  }, []);

  useImperativeHandle(ref, () => ({
    capture(maxSide = 1600, quality = 0.92) {
      const v = video.current;
      if (!v || !v.videoWidth) return Promise.reject(new Error('The camera is not ready yet.'));
      const scale = Math.min(1, maxSide / Math.max(v.videoWidth, v.videoHeight));
      const c = document.createElement('canvas');
      c.width = Math.round(v.videoWidth * scale);
      c.height = Math.round(v.videoHeight * scale);
      c.getContext('2d').drawImage(v, 0, 0, c.width, c.height);
      return new Promise((res, rej) =>
        c.toBlob((b) => (b ? res({ blob: b, width: c.width, height: c.height }) : rej(new Error('Capture failed.'))), 'image/jpeg', quality));
    },
    /** Mean brightness of the faces (regions as fractions of the frame) or of the whole frame; null if not ready. */
    luma(regions) {
      const v = video.current;
      if (!v || !v.videoWidth) return null;
      if (!meter.current) { meter.current = document.createElement('canvas'); meter.current.width = 160; meter.current.height = 90; }
      const ctx = meter.current.getContext('2d', { willReadFrequently: true });
      ctx.drawImage(v, 0, 0, 160, 90);
      return lumaOf(ctx.getImageData(0, 0, 160, 90).data, 160, 90, regions);
    },
    track() { return video.current?.srcObject?.getVideoTracks?.()[0] || null; },
  }));

  if (error) return <div className="cam-error">{error}</div>;
  return (
    <div className={`cam ${mirror ? 'mirror' : ''}`}>
      <video ref={video} autoPlay playsInline muted onLoadedMetadata={() => setReady(true)} />
      {!ready && <div className="cam-wait">Starting camera…</div>}
      <div className="overlay-layer">{children}</div>
    </div>
  );
});

export default Camera;

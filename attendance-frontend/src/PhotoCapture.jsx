import { useEffect, useRef } from 'react';
import Camera from './Camera.jsx';
import { useToast } from './ui.jsx';

/** Webcam capture or file upload, 3 to 5 photos. The parent owns the `shots` state: [{ blob, url }]. */
export default function PhotoCapture({ shots, setShots, min = 3, max = 5 }) {
  const toast = useToast();
  const cam = useRef(null);
  const latest = useRef(shots);
  latest.current = shots;
  useEffect(() => () => latest.current.forEach((s) => URL.revokeObjectURL(s.url)), []);

  const addBlob = (blob) => setShots((l) => (l.length >= max ? l : [...l, { blob, url: URL.createObjectURL(blob) }]));
  const snap = async () => {
    try { const { blob } = await cam.current.capture(); addBlob(blob); }
    catch (x) { toast(x.message, 'bad'); }
  };
  const upload = (e) => { [...e.target.files].slice(0, max - shots.length).forEach(addBlob); e.target.value = ''; };
  const drop = (i) => setShots((l) => { URL.revokeObjectURL(l[i].url); return l.filter((_, k) => k !== i); });

  return (
    <div>
      <Camera ref={cam} mirror />
      <div className="row" style={{ marginTop: 12 }}>
        <button type="button" className="btn primary" onClick={snap} disabled={shots.length >= max}>Capture photo</button>
        <label className="btn ghost" style={{ cursor: 'pointer' }}>Upload photos
          <input type="file" accept="image/jpeg,image/png" multiple hidden onChange={upload} /></label>
        <span className="muted">{shots.length} / {max} photos (minimum {min})</span>
      </div>
      {shots.length > 0 && (
        <div className="thumbs">
          {shots.map((s, i) => (
            <div className="thumb" key={s.url}><img src={s.url} alt={`Photo ${i + 1}`} />
              <button type="button" className="btn icon sm" onClick={() => drop(i)} aria-label={`Remove photo ${i + 1}`}>✕</button></div>
          ))}
        </div>
      )}
    </div>
  );
}

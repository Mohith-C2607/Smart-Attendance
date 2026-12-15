import { useState } from 'react';
import { api } from '../api.js';
import PhotoCapture from '../PhotoCapture.jsx';
import { Modal, useToast } from '../ui.jsx';

const MIN = 3;

/** Re-enroll (or enroll) the face of a student that already exists. */
export default function EnrollModal({ student, onClose, onDone }) {
  const toast = useToast();
  const [shots, setShots] = useState([]);
  const [consent, setConsent] = useState(false);
  const [busy, setBusy] = useState(false);
  const [error, setError] = useState(null);

  const submit = async (force) => {
    setBusy(true); setError(null);
    const fd = new FormData();
    shots.forEach((s, i) => fd.append('images', s.blob, `face-${i}.jpg`));
    fd.append('consent', String(consent));
    fd.append('force', String(force));
    try { await api.upload(`/students/${student.id}/enroll`, fd); toast(`${student.name} enrolled.`); onDone(); onClose(); }
    catch (x) { setError(x); } finally { setBusy(false); }
  };

  const ready = shots.length >= MIN && consent && !busy;
  return (
    <Modal title={`Enroll face: ${student.name}`} onClose={onClose} wide>
      <p className="muted" style={{ marginTop: 0 }}>
        Take {MIN} to 5 clear photos: face the camera, good light, one person only, slightly different angles.
        Only a numeric template is stored, never the photos.
      </p>
      <PhotoCapture shots={shots} setShots={setShots} min={MIN} />
      <label className="check">
        <input type="checkbox" checked={consent} onChange={(e) => setConsent(e.target.checked)} />
        <span>I confirm that {student.name} has consented to face recognition being used for attendance, and I have recorded that consent.</span>
      </label>
      {error && <div className={error.code === 'DUPLICATE_FACE' ? 'notice' : 'errbox'} role="alert">{error.message}</div>}
      <div className="modal-actions">
        <button className="btn ghost" onClick={onClose}>Cancel</button>
        {error?.code === 'DUPLICATE_FACE' && <button className="btn danger" disabled={!ready} onClick={() => submit(true)}>Enroll anyway</button>}
        <button className="btn primary" disabled={!ready} onClick={() => submit(false)}>{busy ? 'Enrolling…' : 'Enroll'}</button>
      </div>
    </Modal>
  );
}

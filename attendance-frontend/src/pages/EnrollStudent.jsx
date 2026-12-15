import { useState } from 'react';
import { Link } from 'react-router-dom';
import { api } from '../api.js';
import PhotoCapture from '../PhotoCapture.jsx';
import { Empty, ErrorBox, Field, Loading, PageHead, useAsync } from '../ui.jsx';

const MIN = 3;

/**
 * Reference doc, section 4.1 and screen 1: ONE form with name, roll number, class and the face photos.
 * Step 1 saves the student with their classes; step 2 enrolls the face. If step 2 fails the student is kept
 * and only the face step is retried, so nothing is created twice.
 */
export default function EnrollStudent() {
  const classes = useAsync(() => api.get('/classes'), []);
  const [f, setF] = useState({ rollNo: '', name: '', email: '' });
  const [picked, setPicked] = useState(new Set());
  const [shots, setShots] = useState([]);
  const [consent, setConsent] = useState(false);
  const [busy, setBusy] = useState(false);
  const [created, setCreated] = useState(null);
  const [error, setError] = useState(null);
  const [done, setDone] = useState(false);
  const [run, setRun] = useState(0);      // changing it remounts the form for "Enroll another"

  const set = (k) => (e) => setF({ ...f, [k]: e.target.value });
  const toggle = (id) => setPicked((s) => { const n = new Set(s); if (n.has(id)) n.delete(id); else n.add(id); return n; });
  const locked = Boolean(created);
  const ready = f.rollNo.trim() && f.name.trim() && picked.size > 0 && shots.length >= MIN && consent && !busy;

  const submit = async (force) => {
    setBusy(true); setError(null);
    try {
      let student = created;
      if (!student) {
        student = await api.post('/students', {
          rollNo: f.rollNo.trim(), name: f.name.trim(), email: f.email.trim() || null, active: true, classIds: [...picked],
        });
        setCreated(student);
      }
      const fd = new FormData();
      shots.forEach((s, i) => fd.append('images', s.blob, `face-${i}.jpg`));
      fd.append('consent', String(consent));
      fd.append('force', String(force));
      await api.upload(`/students/${student.id}/enroll`, fd);
      setDone(true);
    } catch (x) { setError(x); } finally { setBusy(false); }
  };

  const again = () => {
    setF({ rollNo: '', name: '', email: '' }); setPicked(new Set()); setShots([]); setConsent(false);
    setCreated(null); setError(null); setDone(false); setRun((n) => n + 1);
  };

  if (classes.loading && !classes.data) return <Loading />;
  if (classes.error) return <ErrorBox error={classes.error} retry={classes.reload} />;

  if (done) {
    const names = classes.data.filter((c) => picked.has(c.id)).map((c) => `${c.code} ${c.section}`.trim()).join(', ');
    return (
      <div className="stack">
        <PageHead title="Student enrolled" />
        <section className="card">
          <p style={{ marginTop: 0 }}><strong>{created.name}</strong> ({created.rollNo}) is enrolled in <strong>{names}</strong> and their face is ready for scanning.</p>
          <div className="row"><button className="btn primary" onClick={again}>Enroll another student</button><Link className="btn ghost" to="/students">View students</Link></div>
        </section>
      </div>
    );
  }

  return (
    <div className="stack" key={run}>
      <PageHead title="Enroll student" sub="Student details, class and face photos in one step." />
      {classes.data.length === 0 ? (
        <section className="card"><Empty>You need a class first. <Link to="/classes">Create a class</Link>, then come back.</Empty></section>
      ) : (
        <div className="grid cols-2">
          <section className="card">
            <h2>1. Student and class</h2>
            <Field label="Roll number"><input className="input" value={f.rollNo} onChange={set('rollNo')} maxLength={40} disabled={locked} required /></Field>
            <Field label="Name"><input className="input" value={f.name} onChange={set('name')} maxLength={120} disabled={locked} required /></Field>
            <Field label="Email (optional)"><input className="input" type="email" value={f.email} onChange={set('email')} disabled={locked} /></Field>
            <div className="field">
              <span>Class (choose at least one)</span>
              <div style={{ maxHeight: 190, overflow: 'auto' }}>
                {classes.data.map((c) => (
                  <label key={c.id} className="check" style={{ margin: '6px 0' }}>
                    <input type="checkbox" checked={picked.has(c.id)} onChange={() => toggle(c.id)} disabled={locked} />
                    <span>{c.code} {c.section} <small>{c.name} · {c.term}</small></span>
                  </label>
                ))}
              </div>
            </div>
            {locked && <div className="notice">The student record is saved. Only the face step is left; fix the problem below and try again.</div>}
          </section>

          <section className="card">
            <h2>2. Face photos</h2>
            <p className="muted" style={{ marginTop: 0 }}>Take {MIN} to 5 clear photos facing the camera, good light, one person only, slightly different angles. Only a numeric template is stored, never the photos.</p>
            <PhotoCapture shots={shots} setShots={setShots} min={MIN} />
            <label className="check">
              <input type="checkbox" checked={consent} onChange={(e) => setConsent(e.target.checked)} />
              <span>The student has consented to face recognition being used for attendance, and I have recorded that consent.</span>
            </label>
            {error && <div className={error.code === 'DUPLICATE_FACE' ? 'notice' : 'errbox'} role="alert">{error.message}</div>}
            <div className="modal-actions">
              {error?.code === 'DUPLICATE_FACE' && <button className="btn danger" disabled={!ready} onClick={() => submit(true)}>Enroll anyway</button>}
              <button className="btn primary" disabled={!ready} onClick={() => submit(false)}>{busy ? 'Enrolling…' : 'Enroll student'}</button>
            </div>
          </section>
        </div>
      )}
    </div>
  );
}

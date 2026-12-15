import { useCallback, useEffect, useRef, useState } from 'react';
import { Link, useParams } from 'react-router-dom';
import { Client } from '@stomp/stompjs';
import { api, getToken, wsUrl } from '../api.js';
import Camera from '../Camera.jsx';
import { Badge, Empty, ErrorBox, Field, Loading, Modal, PageHead, fmtDT, statusKind, useAsync, useToast } from '../ui.jsx';

const STATUSES = ['PRESENT', 'ABSENT', 'LATE', 'EXCUSED'];
const pct = (v) => `${Math.round(v * 100)}%`;

/** AR layer. Green: recognised. Gold: needs review. Red: a face was found but not recognised. */
function Boxes({ scan }) {
  if (!scan) return null;
  return scan.faces.map((f, i) => {
    let kind = 'bad'; let label = 'Not recognised';
    if (f.matched) { kind = ''; label = `${f.name} ${pct(f.score)}`; }
    else if (f.flagged) { kind = 'warn'; label = f.flagReason === 'LOW_CONFIDENCE' ? `Review: ${f.name}? ${pct(f.score)}` : `Review: ${f.name} (seen twice)`; }
    return (
      <div key={i} className={`box ${kind}`} style={{
        left: `${(f.box.x / scan.imageWidth) * 100}%`, top: `${(f.box.y / scan.imageHeight) * 100}%`,
        width: `${(f.box.w / scan.imageWidth) * 100}%`, height: `${(f.box.h / scan.imageHeight) * 100}%`,
      }}><span>{label}</span></div>
    );
  });
}

function Summary({ scan }) {
  if (!scan) return null;
  const ok = scan.faces.filter((f) => f.matched).length;
  const review = scan.faces.filter((f) => !f.matched && f.flagged).length;
  const unknown = scan.faces.length - ok - review;
  return (
    <div className="chips" aria-live="polite">
      <Badge kind="neutral">{scan.faces.length} face{scan.faces.length === 1 ? '' : 's'} found</Badge>
      <Badge kind="ok">{ok} recognised</Badge>
      <Badge kind="warn">{review} to review</Badge>
      <Badge kind="bad">{unknown} not recognised</Badge>
    </div>
  );
}

function OverrideModal({ row, onClose, onDone }) {
  const toast = useToast();
  const [status, setStatus] = useState(row.status === 'PRESENT' ? 'ABSENT' : 'PRESENT');
  const [reason, setReason] = useState('');
  const [busy, setBusy] = useState(false);
  const submit = async (e) => {
    e.preventDefault(); setBusy(true);
    try { await api.patch(`/attendance/${row.id}`, { status, reason }); toast(`${row.name} marked ${status.toLowerCase()}.`); onDone(); onClose(); }
    catch (x) { toast(x.message, 'bad'); setBusy(false); }
  };
  return (
    <Modal title={`Change attendance: ${row.name}`} onClose={onClose}>
      <form onSubmit={submit}>
        <Field label="Status"><select className="input" value={status} onChange={(e) => setStatus(e.target.value)}>
          {STATUSES.filter((s) => s !== row.status).map((s) => <option key={s}>{s}</option>)}</select></Field>
        <Field label="Reason" hint="Required. It is saved in the audit log with your name and the time.">
          <textarea className="input" value={reason} onChange={(e) => setReason(e.target.value)} maxLength={500} required /></Field>
        <div className="modal-actions"><button type="button" className="btn ghost" onClick={onClose}>Cancel</button><button className="btn primary" disabled={busy || !reason.trim()}>Save change</button></div>
      </form>
    </Modal>
  );
}

function AuditModal({ id, onClose }) {
  const { data, error } = useAsync(() => api.get(`/sessions/${id}/audit`), [id]);
  return (
    <Modal title="Audit log" onClose={onClose} wide>
      {error ? <ErrorBox error={error} /> : !data ? <Loading /> : data.length === 0 ? <Empty>No manual changes were made.</Empty> : (
        <div className="tbl-wrap"><table className="tbl">
          <thead><tr><th>When</th><th>Student</th><th>Change</th><th>By</th><th>Reason</th></tr></thead>
          <tbody>{data.map((a) => (
            <tr key={a.id}><td>{fmtDT(a.changedAt)}</td><td>{a.rollNo} {a.studentName}</td>
              <td>{a.oldStatus} → {a.newStatus}</td><td>{a.changedBy}</td><td>{a.reason}</td></tr>
          ))}</tbody>
        </table></div>
      )}
    </Modal>
  );
}

/** Faces the AI was not sure about: confirm a suggestion, pick the student by hand, or dismiss. */
function ReviewRow({ item, attendance, sessionId, onChange }) {
  const toast = useToast();
  const [pick, setPick] = useState('');
  const [busy, setBusy] = useState(false);
  const candidates = attendance.filter((a) => a.status !== 'PRESENT');

  const finish = async (studentId) => {
    setBusy(true);
    try {
      if (studentId) {
        const row = attendance.find((a) => a.studentId === studentId);
        if (row && row.status !== 'PRESENT')
          await api.patch(`/attendance/${row.id}`, { status: 'PRESENT', reason: 'Confirmed by teacher from the review list' });
        toast('Marked present.');
      }
      await api.del(`/sessions/${sessionId}/review/${item.id}`);
      onChange();
    } catch (x) { toast(x.message, 'bad'); } finally { setBusy(false); }
  };

  const suggested = item.suggestedStudentId != null;
  return (
    <div className="review-row">
      <div>
        {!suggested ? <Badge kind="bad">Not recognised</Badge>
          : item.flagReason === 'LOW_CONFIDENCE' ? <Badge kind="warn">Possible match</Badge> : <Badge kind="warn">Seen twice</Badge>}{' '}
        {suggested ? <>Looks like <strong>{item.suggestedName}</strong> <small>({pct(item.score)})</small></> : <small>best score {pct(item.score)}</small>}
      </div>
      <div className="row">
        {suggested ? (
          <>
            <button className="btn primary sm" disabled={busy} onClick={() => finish(item.suggestedStudentId)}>Confirm present</button>
            <button className="btn ghost sm" disabled={busy} onClick={() => finish(null)}>Not them</button>
          </>
        ) : (
          <>
            <select className="input" style={{ width: 190, padding: '5px 8px' }} aria-label="Who is this?" value={pick} onChange={(e) => setPick(e.target.value)}>
              <option value="">Who is this?</option>
              {candidates.map((a) => <option key={a.studentId} value={a.studentId}>{a.rollNo} {a.name}</option>)}
            </select>
            <button className="btn primary sm" disabled={busy || !pick} onClick={() => finish(Number(pick))}>Mark present</button>
            <button className="btn ghost sm" disabled={busy} onClick={() => finish(null)}>Dismiss</button>
          </>
        )}
      </div>
    </div>
  );
}

export default function Session() {
  const { id } = useParams();
  const toast = useToast();
  const { data, error, loading, reload } = useAsync(() => api.get(`/sessions/${id}`), [id]);
  const cam = useRef(null);
  const busyRef = useRef(false);
  const runScanRef = useRef(null);
  const [tab, setTab] = useState('camera');       // 'camera' | 'upload'
  const [scan, setScan] = useState(null);
  const [still, setStill] = useState(null);
  const [busy, setBusy] = useState(false);
  const [live, setLive] = useState(false);
  const [uploadLog, setUploadLog] = useState([]);
  const [override, setOverride] = useState(null);
  const [auditing, setAuditing] = useState(false);

  const open = data?.session.status === 'OPEN';

  // The server pushes a message after every scan or change. A failure here is not fatal.
  useEffect(() => {
    const client = new Client({ brokerURL: wsUrl(), connectHeaders: { Authorization: `Bearer ${getToken()}` }, reconnectDelay: 5000 });
    client.onConnect = () => client.subscribe(`/topic/sessions/${id}`, () => reload());
    client.activate();
    return () => { client.deactivate(); };
  }, [id, reload]);

  const runScan = useCallback(async (blob, isLive = false) => {
    if (busyRef.current) return null;
    busyRef.current = true; setBusy(true);
    try {
      const fd = new FormData();
      fd.append('image', blob, 'scan.jpg');
      const r = await api.upload(`/sessions/${id}/scan${isLive ? '?live=true' : ''}`, fd);
      setScan(r); reload();
      if (r.skippedOutdatedTemplates && !isLive) toast(`${r.skippedOutdatedTemplates} student(s) need re-enrollment and were skipped.`, 'bad');
      return r;
    } catch (x) {
      toast(x.message, 'bad');
      if ([403, 409, 503].includes(x.status)) setLive(false);
      return null;
    } finally { busyRef.current = false; setBusy(false); }
  }, [id, reload, toast]);
  runScanRef.current = runScan;

  // Camera: take one photo and scan it
  const takePhoto = async () => {
    try { const { blob } = await cam.current.capture(1920); await runScan(blob, false); }
    catch (x) { toast(x.message, 'bad'); }
  };

  // Camera: live mode scans again as soon as the previous scan finishes, so boxes follow the room
  useEffect(() => {
    if (!live || !open || tab !== 'camera') return undefined;
    let stop = false; let timer;
    const tick = async () => {
      if (stop) return;
      try { const { blob } = await cam.current.capture(1280); await runScanRef.current(blob, true); }
      catch { /* camera not ready yet; try again */ }
      if (!stop) timer = setTimeout(tick, 400);
    };
    tick();
    return () => { stop = true; clearTimeout(timer); };
  }, [live, open, tab]);

  useEffect(() => () => { if (still) URL.revokeObjectURL(still); }, [still]);

  // Upload: scan every chosen photo, one after another
  const uploadPhotos = async (e) => {
    const files = [...e.target.files]; e.target.value = '';
    for (const f of files) {
      setScan(null); setStill(URL.createObjectURL(f));
      const r = await runScan(f, false);
      if (r) {
        const ok = r.faces.filter((x) => x.matched).length;
        const rev = r.faces.filter((x) => !x.matched && x.flagged).length;
        setUploadLog((l) => [...l, `${f.name}: ${r.faces.length} face(s), ${ok} marked present, ${rev} to review, ${r.faces.length - ok - rev} not recognised`]);
      }
    }
  };

  const switchTab = (t) => { setLive(false); setScan(null); setStill(null); setTab(t); };

  const finalize = async () => {
    if (!window.confirm('Finalize this session? Scanning stops. Later changes need a reason and are logged.')) return;
    try { await api.post(`/sessions/${id}/finalize`); setLive(false); toast('Session finalized.'); reload(); }
    catch (x) { toast(x.message, 'bad'); }
  };

  if (loading && !data) return <Loading />;
  if (error) return <ErrorBox error={error} retry={reload} />;
  const { session: s, attendance, review, present, enrolled } = data;
  const suggested = new Set(review.filter((r) => r.suggestedStudentId != null).map((r) => r.suggestedStudentId));

  return (
    <div className="stack">
      <PageHead title={`${s.classCode} · ${fmtDT(s.startsAt)}`} sub={`${s.className} · taught by ${s.teacherName}`}>
        <Badge kind={statusKind(s.status)}>{s.status}</Badge>
        <Link className="btn ghost" to={`/classes/${s.classId}`}>Back to class</Link>
        <button className="btn ghost" onClick={() => setAuditing(true)}>Audit log</button>
        {open && <button className="btn primary" onClick={finalize}>Finalize</button>}
      </PageHead>

      <section className="card">
        <div className="row spread">
          <h2>{live && <span className="live-dot" aria-hidden="true" />}Take attendance</h2>
          <div className="counter" aria-label="Present out of enrolled">{present} / {enrolled}</div>
        </div>

        {!open ? <div className="notice">This session is finalized. Use “Change” in the table to correct a record.</div> : (
          <>
            <div className="tabs" role="tablist">
              <button role="tab" aria-selected={tab === 'camera'} className={`tab ${tab === 'camera' ? 'active' : ''}`} onClick={() => switchTab('camera')}>Take photo</button>
              <button role="tab" aria-selected={tab === 'upload'} className={`tab ${tab === 'upload' ? 'active' : ''}`} onClick={() => switchTab('upload')}>Upload photo</button>
            </div>

            {tab === 'camera' ? (
              <>
                <Camera ref={cam} facing="environment"><Boxes scan={scan} /></Camera>
                <div className="row" style={{ marginTop: 12 }}>
                  <button className="btn primary" onClick={takePhoto} disabled={busy || live}>{busy && !live ? 'Scanning…' : 'Take photo and scan'}</button>
                  <button className={`btn ${live ? 'danger' : ''}`} onClick={() => setLive(!live)}>{live ? 'Stop live scanning' : 'Start live scanning'}</button>
                </div>
              </>
            ) : (
              <>
                {still ? (
                  <div className="cam"><img className="still" src={still} alt="Uploaded classroom photo" /><div className="overlay-layer"><Boxes scan={scan} /></div></div>
                ) : (
                  <label className="drop"><strong>Choose one or more classroom photos</strong><span>JPEG or PNG, up to 10 MB each</span>
                    <input type="file" accept="image/jpeg,image/png" multiple hidden onChange={uploadPhotos} /></label>
                )}
                {still && (
                  <div className="row" style={{ marginTop: 12 }}>
                    <label className="btn primary" style={{ cursor: 'pointer' }}>{busy ? 'Scanning…' : 'Upload another photo'}
                      <input type="file" accept="image/jpeg,image/png" multiple hidden disabled={busy} onChange={uploadPhotos} /></label>
                  </div>
                )}
                {uploadLog.length > 0 && <ul className="muted" style={{ margin: '12px 0 0', paddingLeft: 18 }}>{uploadLog.map((l, i) => <li key={i}>{l}</li>)}</ul>}
              </>
            )}

            <Summary scan={scan} />
            {scan && scan.faces.length === 0 && <p className="muted" style={{ marginBottom: 0 }}>No faces found in this picture. Move closer, face the camera, or improve the light.</p>}
            <p className="muted" style={{ marginBottom: 0 }}>
              <span style={{ color: 'var(--sage)' }}>Green</span>: recognised and marked present. <span style={{ color: 'var(--sand)' }}>Gold</span>: needs your review. <span style={{ color: 'var(--danger)' }}>Red</span>: a face was found but not recognised.
            </p>
          </>
        )}
        {scan && scan.studentsWithoutTemplate > 0 && <p className="muted">{scan.studentsWithoutTemplate} student(s) have no face enrolled; mark them by hand.</p>}
      </section>

      <section className="card">
        <h2>Needs your review ({review.length})</h2>
        {review.length === 0 ? <Empty>Nothing to review. Faces the system is unsure about will appear here.</Empty> : (
          <div>{review.map((r) => <ReviewRow key={r.id} item={r} attendance={attendance} sessionId={id} onChange={reload} />)}</div>
        )}
      </section>

      <section className="card">
        <h2>Attendance</h2>
        {attendance.length === 0 ? <Empty>No students in this class.</Empty> : (
          <div className="tbl-wrap"><table className="tbl">
            <thead><tr><th>Roll no</th><th>Name</th><th>Status</th><th>Match</th><th>Source</th><th>Time</th><th /></tr></thead>
            <tbody>
              {attendance.map((a) => (
                <tr key={a.id}>
                  <td>{a.rollNo}</td>
                  <td>{a.name}{!a.hasTemplate && <> <Badge>No face enrolled</Badge></>}</td>
                  <td><Badge kind={statusKind(a.status)}>{a.status}</Badge>{a.status !== 'PRESENT' && suggested.has(a.studentId) && <> <Badge kind="warn">Review</Badge></>}</td>
                  <td>{a.score == null ? '—' : pct(a.score)}</td>
                  <td><small>{a.source === 'MANUAL' ? 'Manual' : 'Auto'}</small></td>
                  <td><small>{a.markedAt ? new Date(a.markedAt).toLocaleTimeString([], { timeStyle: 'short' }) : '—'}</small></td>
                  <td className="right"><button className="btn ghost sm" onClick={() => setOverride(a)}>Change</button></td>
                </tr>
              ))}
            </tbody>
          </table></div>
        )}
      </section>

      {override && <OverrideModal row={override} onClose={() => setOverride(null)} onDone={reload} />}
      {auditing && <AuditModal id={id} onClose={() => setAuditing(false)} />}
    </div>
  );
}

import { useEffect, useState } from 'react';
import { Link } from 'react-router-dom';
import { api } from '../api.js';
import { useAuth } from '../auth.jsx';
import { Badge, Empty, ErrorBox, Field, Loading, Modal, PageHead, fmtDT, statusKind, useAsync, useToast } from '../ui.jsx';
import EnrollModal from './EnrollModal.jsx';

function StudentForm({ initial, onClose, onDone }) {
  const toast = useToast();
  const [f, setF] = useState({ rollNo: initial?.rollNo || '', name: initial?.name || '', email: initial?.email || '', active: initial?.active ?? true });
  const classes = useAsync(() => api.get('/classes?includeArchived=true'), []);
  const detail = useAsync(() => (initial ? api.get(`/students/${initial.id}`) : Promise.resolve(null)), [initial?.id]);
  const [picked, setPicked] = useState(new Set());
  useEffect(() => { if (detail.data?.classIds) setPicked(new Set(detail.data.classIds)); }, [detail.data]);
  const set = (k) => (e) => setF({ ...f, [k]: e.target.value });
  const toggle = (id) => setPicked((s) => { const n = new Set(s); if (n.has(id)) n.delete(id); else n.add(id); return n; });
  // when editing, wait for the current memberships so saving cannot wipe them by mistake
  const ready = Boolean(classes.data) && (!initial || Boolean(detail.data));

  const submit = async (e) => {
    e.preventDefault();
    const body = { ...f, email: f.email.trim() || null, classIds: [...picked] };
    try {
      if (initial) await api.put(`/students/${initial.id}`, body); else await api.post('/students', body);
      toast('Saved.'); onDone(); onClose();
    } catch (x) { toast(x.message, 'bad'); }
  };
  return (
    <Modal title={initial ? 'Edit student' : 'New student'} onClose={onClose}>
      <form onSubmit={submit}>
        <Field label="Roll number"><input className="input" value={f.rollNo} onChange={set('rollNo')} maxLength={40} required /></Field>
        <Field label="Name"><input className="input" value={f.name} onChange={set('name')} maxLength={120} required /></Field>
        <Field label="Email (optional)"><input className="input" type="email" value={f.email} onChange={set('email')} /></Field>
        <div className="field">
          <span>Classes</span>
          {classes.error ? <ErrorBox error={classes.error} retry={classes.reload} /> : !classes.data ? <small>Loading classes…</small> :
            classes.data.length === 0 ? <small>No classes yet. Create one under Classes, then assign students there or here.</small> : (
              <div style={{ maxHeight: 170, overflow: 'auto' }}>
                {classes.data.map((c) => (
                  <label key={c.id} className="check" style={{ margin: '6px 0' }}>
                    <input type="checkbox" checked={picked.has(c.id)} onChange={() => toggle(c.id)} />
                    <span>{c.code} {c.section} <small>{c.name}{c.archived ? ' (archived)' : ''}</small></span>
                  </label>
                ))}
              </div>
            )}
        </div>
        {initial && (
          <label className="check"><input type="checkbox" checked={f.active} onChange={(e) => setF({ ...f, active: e.target.checked })} />
            <span>Active. Deactivating also deletes the face template.</span></label>
        )}
        <div className="modal-actions"><button type="button" className="btn ghost" onClick={onClose}>Cancel</button><button className="btn primary" disabled={!ready}>Save</button></div>
      </form>
    </Modal>
  );
}

function AssignClasses({ student, onClose, onDone }) {
  const toast = useToast();
  const classes = useAsync(() => api.get('/classes?includeArchived=true'), []);
  const detail = useAsync(() => api.get(`/students/${student.id}`), [student.id]);
  const [picked, setPicked] = useState(new Set());
  const [busy, setBusy] = useState(false);
  useEffect(() => { if (detail.data) setPicked(new Set(detail.data.classIds || [])); }, [detail.data]);
  const toggle = (id) => setPicked((x) => { const n = new Set(x); if (n.has(id)) n.delete(id); else n.add(id); return n; });

  const save = async () => {
    setBusy(true);
    try {
      await api.put(`/students/${student.id}`, { rollNo: student.rollNo, name: student.name, email: student.email || null, active: student.active, classIds: [...picked] });
      toast(`Classes updated for ${student.name}.`); onDone(); onClose();
    } catch (x) { toast(x.message, 'bad'); setBusy(false); }
  };
  const ready = classes.data && detail.data;
  return (
    <Modal title={`Classes for ${student.name}`} onClose={onClose}>
      {classes.error || detail.error ? <ErrorBox error={classes.error || detail.error} /> : !ready ? <Loading /> :
        classes.data.length === 0 ? <div className="notice">No classes exist yet. Create a class first.</div> : (
          <>
            <p className="muted" style={{ marginTop: 0 }}>Tick every class this student belongs to.</p>
            <div style={{ maxHeight: 320, overflow: 'auto' }}>
              {classes.data.map((c) => (
                <label key={c.id} className="check"><input type="checkbox" checked={picked.has(c.id)} onChange={() => toggle(c.id)} />
                  <span>{c.code} {c.section} <small>{c.name}{c.archived ? ' (archived)' : ''}</small></span></label>
              ))}
            </div>
            <div className="modal-actions"><button className="btn ghost" onClick={onClose}>Cancel</button>
              <button className="btn primary" disabled={busy} onClick={save}>Save classes</button></div>
          </>
        )}
    </Modal>
  );
}

function ImportCsv({ onClose, onDone }) {
  const toast = useToast();
  const classes = useAsync(() => api.get('/classes'), []);
  const [file, setFile] = useState(null);
  const [classId, setClassId] = useState('');
  const [result, setResult] = useState(null);
  const [busy, setBusy] = useState(false);

  const submit = async (e) => {
    e.preventDefault(); setBusy(true);
    const fd = new FormData(); fd.append('file', file);
    try { setResult(await api.upload(`/students/import${classId ? `?classId=${classId}` : ''}`, fd)); onDone(); }
    catch (x) { toast(x.message, 'bad'); } finally { setBusy(false); }
  };
  return (
    <Modal title="Import students from CSV" onClose={onClose}>
      {result ? (
        <>
          <div className="notice">{result.created} student(s) created{result.errors.length ? `, ${result.errors.length} row(s) skipped.` : '.'}</div>
          {result.errors.length > 0 && (
            <div className="tbl-wrap" style={{ maxHeight: 220, overflow: 'auto', marginTop: 12 }}><table className="tbl"><tbody>
              {result.errors.map((r, i) => <tr key={i}><td>Row {r.row}</td><td>{r.message}</td></tr>)}
            </tbody></table></div>
          )}
          <div className="modal-actions"><button className="btn primary" onClick={onClose}>Done</button></div>
        </>
      ) : (
        <form onSubmit={submit}>
          <p className="muted" style={{ marginTop: 0 }}>The first row must be a header with <code>roll_no</code>, <code>name</code> and optionally <code>email</code>.</p>
          <Field label="CSV file"><input className="input" type="file" accept=".csv,text/csv" onChange={(e) => setFile(e.target.files[0])} required /></Field>
          <Field label="Add to class (optional)">
            <select className="input" value={classId} onChange={(e) => setClassId(e.target.value)}>
              <option value="">Do not add to a class</option>
              {(classes.data || []).map((c) => <option key={c.id} value={c.id}>{c.code} {c.section} — {c.name}</option>)}
            </select>
          </Field>
          <div className="modal-actions"><button type="button" className="btn ghost" onClick={onClose}>Cancel</button><button className="btn primary" disabled={!file || busy}>{busy ? 'Importing…' : 'Import'}</button></div>
        </form>
      )}
    </Modal>
  );
}

export default function Students() {
  const { isAdmin } = useAuth();
  const toast = useToast();
  const [q, setQ] = useState('');
  const [debounced, setDebounced] = useState('');
  const [page, setPage] = useState(0);
  useEffect(() => { const t = setTimeout(() => { setDebounced(q); setPage(0); }, 300); return () => clearTimeout(t); }, [q]);

  const { data, error, loading, reload } = useAsync(() => api.get(`/students?q=${encodeURIComponent(debounced)}&page=${page}&size=25`), [debounced, page]);
  const [editing, setEditing] = useState(null);   // student, or {} for new
  const [enrolling, setEnrolling] = useState(null);
  const [importing, setImporting] = useState(false);
  const [classesFor, setClassesFor] = useState(null);

  const dropTemplate = async (s) => {
    if (!window.confirm(`Delete the face template for ${s.name}? They will need to be enrolled again.`)) return;
    try { await api.del(`/students/${s.id}/template`); toast('Template deleted.'); reload(); }
    catch (x) { toast(x.message, 'bad'); }
  };

  const label = { NONE: 'Not enrolled', CURRENT: 'Enrolled', OUTDATED: 'Re-enroll needed' };

  return (
    <div className="stack">
      <PageHead title="Students" sub={isAdmin ? 'Add students and enroll their faces.' : 'Students in your classes.'}>
        {isAdmin && <button className="btn ghost" onClick={() => setImporting(true)}>Import CSV</button>}
        {isAdmin && <button className="btn ghost" onClick={() => setEditing({})}>Add without photos</button>}
        {isAdmin && <Link className="btn primary" to="/students/enroll">Enroll student</Link>}
      </PageHead>

      <input className="input" style={{ maxWidth: 380 }} placeholder="Search by name or roll number" aria-label="Search students" value={q} onChange={(e) => setQ(e.target.value)} />

      <section className="card">
        {loading && !data ? <Loading /> : error ? <ErrorBox error={error} retry={reload} /> :
          data.content.length === 0 ? <Empty>No students found.</Empty> : (
            <>
              <div className="tbl-wrap"><table className="tbl">
                <thead><tr><th>Roll no</th><th>Name</th><th>Face</th><th>Consent</th>{isAdmin && <th />}</tr></thead>
                <tbody>
                  {data.content.map((s) => (
                    <tr key={s.id}>
                      <td>{s.rollNo}</td>
                      <td>{s.name}{!s.active && <> <Badge kind="bad">Inactive</Badge></>}<br /><small>{s.email}</small></td>
                      <td><Badge kind={statusKind(s.templateStatus)}>{label[s.templateStatus]}</Badge></td>
                      <td><small>{fmtDT(s.consentAt)}</small></td>
                      {isAdmin && (
                        <td className="right">
                          {s.active && <button className="btn primary sm" onClick={() => setEnrolling(s)}>{s.templateStatus === 'NONE' ? 'Enroll' : 'Re-enroll'}</button>}{' '}
                          <button className="btn sm" onClick={() => setClassesFor(s)}>Classes</button>{' '}
                          <button className="btn ghost sm" onClick={() => setEditing(s)}>Edit</button>{' '}
                          {s.templateStatus !== 'NONE' && <button className="btn danger sm" onClick={() => dropTemplate(s)}>Delete face</button>}
                        </td>
                      )}
                    </tr>
                  ))}
                </tbody>
              </table></div>
              <div className="row spread" style={{ marginTop: 12 }}>
                <small>{data.totalElements} students · page {data.page + 1} of {Math.max(data.totalPages, 1)}</small>
                <div className="row">
                  <button className="btn ghost sm" disabled={page === 0} onClick={() => setPage(page - 1)}>Previous</button>
                  <button className="btn ghost sm" disabled={page + 1 >= data.totalPages} onClick={() => setPage(page + 1)}>Next</button>
                </div>
              </div>
            </>
          )}
      </section>

      {editing && <StudentForm initial={editing.id ? editing : null} onClose={() => setEditing(null)} onDone={reload} />}
      {enrolling && <EnrollModal student={enrolling} onClose={() => setEnrolling(null)} onDone={reload} />}
      {classesFor && <AssignClasses student={classesFor} onClose={() => setClassesFor(null)} onDone={reload} />}
      {importing && <ImportCsv onClose={() => setImporting(false)} onDone={reload} />}
    </div>
  );
}

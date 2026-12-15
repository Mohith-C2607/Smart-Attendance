import { useState } from 'react';
import { Link } from 'react-router-dom';
import { api } from '../api.js';
import { useAuth } from '../auth.jsx';
import { AddStudents, AssignTeachers } from './ClassModals.jsx';
import { useTakeAttendance } from '../useTakeAttendance.js';
import { Badge, Empty, ErrorBox, Field, Loading, Modal, PageHead, useAsync, useToast } from '../ui.jsx';

export function ClassForm({ initial, onClose, onDone }) {
  const toast = useToast();
  const [f, setF] = useState({
    code: initial?.code || '', name: initial?.name || '', section: initial?.section || '', term: initial?.term || '',
    matchThreshold: initial?.matchThreshold ?? '', archived: initial?.archived || false,
  });
  const [busy, setBusy] = useState(false);
  const set = (k) => (e) => setF({ ...f, [k]: e.target.value });

  const submit = async (e) => {
    e.preventDefault(); setBusy(true);
    const body = { ...f, matchThreshold: f.matchThreshold === '' ? null : Number(f.matchThreshold) };
    try {
      if (initial) await api.put(`/classes/${initial.id}`, body); else await api.post('/classes', body);
      toast(initial ? 'Class updated.' : 'Class created.'); onDone(); onClose();
    } catch (x) { toast(x.message, 'bad'); } finally { setBusy(false); }
  };

  return (
    <Modal title={initial ? 'Edit class' : 'New class'} onClose={onClose}>
      <form onSubmit={submit}>
        <div className="row">
          <div style={{ flex: 1 }}><Field label="Code"><input className="input" value={f.code} onChange={set('code')} maxLength={40} required /></Field></div>
          <div style={{ flex: 1 }}><Field label="Section"><input className="input" value={f.section} onChange={set('section')} maxLength={40} /></Field></div>
        </div>
        <Field label="Name"><input className="input" value={f.name} onChange={set('name')} maxLength={160} required /></Field>
        <Field label="Term"><input className="input" value={f.term} onChange={set('term')} maxLength={40} placeholder="e.g. 2026-1" required /></Field>
        <Field label="Match threshold (optional)" hint="0.05 to 1.00. Leave empty for the default (0.40). Higher means stricter matching.">
          <input className="input" type="number" step="0.01" min="0.05" max="1" value={f.matchThreshold} onChange={set('matchThreshold')} />
        </Field>
        {initial && (
          <label className="check"><input type="checkbox" checked={f.archived} onChange={(e) => setF({ ...f, archived: e.target.checked })} />
            <span>Archived (hidden from teachers; history is kept)</span></label>
        )}
        <div className="modal-actions"><button type="button" className="btn ghost" onClick={onClose}>Cancel</button><button className="btn primary" disabled={busy}>Save</button></div>
      </form>
    </Modal>
  );
}

export default function Classes() {
  const { isAdmin } = useAuth();
  const [archived, setArchived] = useState(false);
  const { data, error, loading, reload } = useAsync(() => api.get(`/classes?includeArchived=${archived}`), [archived]);
  const { take, busyId } = useTakeAttendance();
  const [creating, setCreating] = useState(false);
  const [modal, setModal] = useState(null); // { type: 'teachers' | 'students', cls }

  return (
    <div className="stack">
      <PageHead title="Classes" sub={isAdmin ? 'Create classes and assign teachers.' : 'The classes assigned to you.'}>
        {isAdmin && <label className="row muted"><input type="checkbox" checked={archived} onChange={(e) => setArchived(e.target.checked)} /> Show archived</label>}
        {isAdmin && <button className="btn primary" onClick={() => setCreating(true)}>New class</button>}
      </PageHead>
      <section className="card">
        {loading && !data ? <Loading /> : error ? <ErrorBox error={error} retry={reload} /> :
          data.length === 0 ? <Empty>No classes to show.</Empty> : (
            <div className="tbl-wrap"><table className="tbl">
              <thead><tr><th>Class</th><th>Term</th><th>Students</th><th>Teachers</th><th /></tr></thead>
              <tbody>
                {data.map((c) => (
                  <tr key={c.id}>
                    <td><Link to={`/classes/${c.id}`}><strong>{c.code} {c.section}</strong></Link><br /><small>{c.name}</small></td>
                    <td>{c.term}</td>
                    <td>{c.studentCount}</td>
                    <td>{c.teachers.map((t) => t.name).join(', ') || <Badge kind="warn">No teacher</Badge>}</td>
                    {!isAdmin && (
                      <td className="right"><button className="btn primary sm" disabled={busyId === c.id} onClick={() => take(c)}>Take attendance</button></td>
                    )}
                    {isAdmin && (
                      <td className="right">
                        {c.archived && <Badge>Archived</Badge>}{' '}
                        <button className="btn sm" onClick={() => setModal({ type: 'teachers', cls: c })}>Assign teacher</button>{' '}
                        <button className="btn sm" onClick={() => setModal({ type: 'students', cls: c })}>Add students</button>
                      </td>
                    )}
                  </tr>
                ))}
              </tbody>
            </table></div>
          )}
      </section>
      {creating && <ClassForm onClose={() => setCreating(false)} onDone={reload} />}
      {modal?.type === 'teachers' && <AssignTeachers cls={modal.cls} onClose={() => setModal(null)} onDone={reload} />}
      {modal?.type === 'students' && <AddStudents cls={modal.cls} onClose={() => setModal(null)} onDone={reload} />}
    </div>
  );
}

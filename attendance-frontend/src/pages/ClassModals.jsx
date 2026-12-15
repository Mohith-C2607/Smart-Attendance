import { useState } from 'react';
import { Link } from 'react-router-dom';
import { api } from '../api.js';
import { Badge, Empty, ErrorBox, Loading, Modal, useAsync, useToast } from '../ui.jsx';

/** Pick the teachers of one class (replaces the whole set). */
export function AssignTeachers({ cls, onClose, onDone }) {
  const toast = useToast();
  const users = useAsync(() => api.get('/users'), []);
  const [picked, setPicked] = useState(new Set(cls.teachers.map((t) => t.id)));
  const [busy, setBusy] = useState(false);
  const teachers = (users.data || []).filter((u) => u.role === 'TEACHER' && u.status === 'ACTIVE');
  const toggle = (id) => setPicked((s) => { const n = new Set(s); if (n.has(id)) n.delete(id); else n.add(id); return n; });

  const save = async () => {
    setBusy(true);
    try { await api.put(`/classes/${cls.id}/teachers`, { ids: [...picked] }); toast('Teachers updated.'); onDone(); onClose(); }
    catch (x) { toast(x.message, 'bad'); setBusy(false); }
  };

  return (
    <Modal title={`Assign teachers: ${cls.code} ${cls.section}`} onClose={onClose}>
      {users.error ? <ErrorBox error={users.error} retry={users.reload} /> : users.loading && !users.data ? <Loading /> : teachers.length === 0 ? (
        <div className="notice">
          There are no active teachers yet. Teachers register themselves and need your approval, or you can create one.{' '}
          <Link to="/users">Go to Users</Link>
        </div>
      ) : (
        <>
          <p className="muted" style={{ marginTop: 0 }}>Tick the teachers who may take attendance for this class.</p>
          {teachers.map((t) => (
            <label key={t.id} className="check"><input type="checkbox" checked={picked.has(t.id)} onChange={() => toggle(t.id)} />
              <span>{t.name} <small>{t.email}</small></span></label>
          ))}
          <div className="modal-actions"><button className="btn ghost" onClick={onClose}>Cancel</button>
            <button className="btn primary" disabled={busy} onClick={save}>Save teachers</button></div>
        </>
      )}
    </Modal>
  );
}

/** Search students and add them to one class. */
export function AddStudents({ cls, onClose, onDone }) {
  const toast = useToast();
  const [q, setQ] = useState('');
  const found = useAsync(() => api.get(`/students?q=${encodeURIComponent(q)}&size=20`), [q]);
  const roster = useAsync(() => api.get(`/classes/${cls.id}/students`), [cls.id]);
  const inClass = new Set((roster.data || []).map((s) => s.id));

  const add = async (s) => {
    try { await api.post(`/classes/${cls.id}/students`, { ids: [s.id] }); toast(`${s.name} added to ${cls.code}.`); roster.reload(); onDone(); }
    catch (x) { toast(x.message, 'bad'); }
  };

  return (
    <Modal title={`Add students to ${cls.code} ${cls.section}`} onClose={onClose} wide>
      <input className="input" placeholder="Search by name or roll number" aria-label="Search students" value={q} onChange={(e) => setQ(e.target.value)} autoFocus />
      <div className="tbl-wrap" style={{ marginTop: 12, maxHeight: 360, overflow: 'auto' }}>
        <table className="tbl"><tbody>
          {(found.data?.content || []).filter((s) => s.active).map((s) => (
            <tr key={s.id}><td>{s.rollNo}</td><td>{s.name}</td>
              <td className="right">{inClass.has(s.id) ? <Badge kind="ok">In class</Badge> : <button className="btn sm" onClick={() => add(s)}>Add</button>}</td></tr>
          ))}
        </tbody></table>
        {found.data && found.data.content.length === 0 && (
          <Empty>{q ? 'No students match.' : <>There are no students yet. <Link to="/students/enroll">Enroll a student first</Link>.</>}</Empty>
        )}
      </div>
    </Modal>
  );
}

/** From the teacher's side: tick the classes this teacher takes. Updates each changed class. */
export function AssignClassesToTeacher({ teacher, classes, onClose, onDone }) {
  const toast = useToast();
  const mine = (c) => c.teachers.some((t) => t.id === teacher.id);
  const [picked, setPicked] = useState(new Set(classes.filter(mine).map((c) => c.id)));
  const [busy, setBusy] = useState(false);
  const toggle = (id) => setPicked((s) => { const n = new Set(s); if (n.has(id)) n.delete(id); else n.add(id); return n; });

  const save = async () => {
    setBusy(true);
    let failed = 0;
    for (const c of classes) {
      const want = picked.has(c.id);
      if (want === mine(c)) continue;
      const ids = new Set(c.teachers.map((t) => t.id));
      if (want) ids.add(teacher.id); else ids.delete(teacher.id);
      try { await api.put(`/classes/${c.id}/teachers`, { ids: [...ids] }); }
      catch (x) { failed += 1; toast(`${c.code}: ${x.message}`, 'bad'); }
    }
    setBusy(false);
    if (!failed) toast(`${teacher.name}'s classes updated.`);
    onDone();
    if (!failed) onClose();
  };

  return (
    <Modal title={`Classes for ${teacher.name}`} onClose={onClose}>
      {classes.length === 0 ? <div className="notice">No classes exist yet. Create a class first.</div> : (
        <>
          <p className="muted" style={{ marginTop: 0 }}>Tick every class this teacher takes attendance for.</p>
          <div style={{ maxHeight: 320, overflow: 'auto' }}>
            {classes.map((c) => (
              <label key={c.id} className="check"><input type="checkbox" checked={picked.has(c.id)} onChange={() => toggle(c.id)} />
                <span>{c.code} {c.section} <small>{c.name} · {c.term}</small></span></label>
            ))}
          </div>
          <div className="modal-actions"><button className="btn ghost" onClick={onClose}>Cancel</button>
            <button className="btn primary" disabled={busy} onClick={save}>{busy ? 'Saving…' : 'Save classes'}</button></div>
        </>
      )}
    </Modal>
  );
}

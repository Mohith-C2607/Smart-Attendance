import { useState } from 'react';
import { Link, useNavigate, useParams } from 'react-router-dom';
import { api } from '../api.js';
import { useAuth } from '../auth.jsx';
import { Badge, Empty, ErrorBox, Field, Loading, Modal, PageHead, fmtDT, statusKind, useAsync, useToast } from '../ui.jsx';
import { AddStudents, AssignTeachers } from './ClassModals.jsx';
import { ClassForm } from './Classes.jsx';
import { useTakeAttendance } from '../useTakeAttendance.js';

const localInput = (d) => new Date(d.getTime() - d.getTimezoneOffset() * 60000).toISOString().slice(0, 16);

function StartSession({ cls, onClose }) {
  const toast = useToast();
  const nav = useNavigate();
  const now = new Date();
  const [start, setStart] = useState(localInput(now));
  const [end, setEnd] = useState(localInput(new Date(now.getTime() + 60 * 60000)));
  const [busy, setBusy] = useState(false);

  const submit = async (e) => {
    e.preventDefault(); setBusy(true);
    try {
      const s = await api.post('/sessions', { classId: cls.id, startsAt: new Date(start).toISOString(), endsAt: new Date(end).toISOString() });
      nav(`/sessions/${s.id}`);
    } catch (x) { toast(x.message, 'bad'); setBusy(false); }
  };
  return (
    <Modal title={`Start session: ${cls.code}`} onClose={onClose}>
      <form onSubmit={submit}>
        <Field label="Starts"><input className="input" type="datetime-local" value={start} onChange={(e) => setStart(e.target.value)} required /></Field>
        <Field label="Ends"><input className="input" type="datetime-local" value={end} onChange={(e) => setEnd(e.target.value)} required /></Field>
        <p className="muted">Everyone enrolled starts as absent. Scans mark them present.</p>
        <div className="modal-actions"><button type="button" className="btn ghost" onClick={onClose}>Cancel</button><button className="btn primary" disabled={busy}>Start</button></div>
      </form>
    </Modal>
  );
}

export default function ClassDetail() {
  const { id } = useParams();
  const { isAdmin } = useAuth();
  const toast = useToast();
  const cls = useAsync(() => api.get(`/classes/${id}`), [id]);
  const students = useAsync(() => api.get(`/classes/${id}/students`), [id]);
  const sessions = useAsync(() => api.get(`/sessions?classId=${id}`), [id]);
  const { take, busyId } = useTakeAttendance();
  const [starting, setStarting] = useState(false);
  const [editing, setEditing] = useState(false);
  const [adding, setAdding] = useState(false);
  const [assigning, setAssigning] = useState(false);

  if (cls.loading && !cls.data) return <Loading />;
  if (cls.error) return <ErrorBox error={cls.error} retry={cls.reload} />;
  const c = cls.data;
  const refreshAll = () => { cls.reload(); students.reload(); };

  const remove = async (s) => {
    if (!window.confirm(`Remove ${s.name} from this class?`)) return;
    try { await api.del(`/classes/${id}/students/${s.id}`); toast('Removed.'); refreshAll(); }
    catch (x) { toast(x.message, 'bad'); }
  };

  return (
    <div className="stack">
      <PageHead title={`${c.code} ${c.section}`} sub={`${c.name} · ${c.term}${c.archived ? ' · archived' : ''}`}>
        <Link className="btn ghost" to={`/classes/${id}/report`}>Report</Link>
        {isAdmin && <button className="btn ghost" onClick={() => setEditing(true)}>Edit</button>}
        {!c.archived && <button className="btn ghost" onClick={() => setStarting(true)}>Custom time</button>}
        {!c.archived && <button className="btn primary" disabled={busyId === c.id} onClick={() => take(c)}>{busyId === c.id ? 'Opening…' : 'Take attendance'}</button>}
      </PageHead>

      <section className="card">
        <div className="row spread">
          <h2>Teachers</h2>
          {isAdmin && <button className="btn sm" onClick={() => setAssigning(true)}>Assign teachers</button>}
        </div>
        {c.teachers.length === 0
          ? <Empty>No teacher is assigned to this class yet.</Empty>
          : <div className="row">{c.teachers.map((t) => <Badge key={t.id} kind="info">{t.name}</Badge>)}</div>}
      </section>

      <div className="grid cols-2">
        <section className="card">
          <div className="row spread"><h2>Students ({c.studentCount})</h2>{isAdmin && <button className="btn sm" onClick={() => setAdding(true)}>Add students</button>}</div>
          {students.loading && !students.data ? <Loading /> : students.error ? <ErrorBox error={students.error} retry={students.reload} /> :
            students.data.length === 0 ? <Empty>No students in this class.</Empty> : (
              <div className="tbl-wrap" style={{ maxHeight: 420, overflow: 'auto' }}><table className="tbl"><tbody>
                {students.data.map((s) => (
                  <tr key={s.id}>
                    <td>{s.rollNo}</td><td>{s.name}</td>
                    <td><Badge kind={statusKind(s.templateStatus)}>{s.templateStatus === 'NONE' ? 'No face' : s.templateStatus === 'OUTDATED' ? 'Re-enroll' : 'Enrolled'}</Badge></td>
                    {isAdmin && <td className="right"><button className="btn ghost sm" onClick={() => remove(s)}>Remove</button></td>}
                  </tr>
                ))}
              </tbody></table></div>
            )}
        </section>

        <section className="card">
          <h2>Sessions</h2>
          {sessions.loading && !sessions.data ? <Loading /> : sessions.error ? <ErrorBox error={sessions.error} retry={sessions.reload} /> :
            sessions.data.length === 0 ? <Empty>No sessions yet.</Empty> : (
              <div className="tbl-wrap" style={{ maxHeight: 420, overflow: 'auto' }}><table className="tbl"><tbody>
                {sessions.data.map((s) => (
                  <tr key={s.id}>
                    <td><Link to={`/sessions/${s.id}`}>{fmtDT(s.startsAt)}</Link><br /><small>{s.teacherName}</small></td>
                    <td className="right"><Badge kind={statusKind(s.status)}>{s.status}</Badge></td>
                  </tr>
                ))}
              </tbody></table></div>
            )}
        </section>
      </div>

      {assigning && <AssignTeachers cls={c} onClose={() => setAssigning(false)} onDone={cls.reload} />}
      {starting && <StartSession cls={c} onClose={() => setStarting(false)} />}
      {editing && <ClassForm initial={c} onClose={() => setEditing(false)} onDone={cls.reload} />}
      {adding && <AddStudents cls={c} onClose={() => setAdding(false)} onDone={refreshAll} />}
    </div>
  );
}

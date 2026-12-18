import { useState } from 'react';
import { Link } from 'react-router-dom';
import { api } from '../api.js';
import { useAuth } from '../auth.jsx';
import { Badge, Empty, ErrorBox, Loading, PageHead, fmtDT, statusKind, useAsync, useToast } from '../ui.jsx';
import { AddStudents, AssignClassesToTeacher, AssignTeachers } from './ClassModals.jsx';
import { ClassForm } from './Classes.jsx';
import { useTakeAttendance } from '../useTakeAttendance.js';
import SheetsCard from './SheetsCard.jsx';
import { CreateUser } from './Users.jsx';

function AdminBlocks({ classes, users, onChange }) {
  const toast = useToast();
  const [modal, setModal] = useState(null);   // { type, ... }
  const teachers = (users.data || []).filter((u) => u.role === 'TEACHER');
  const classList = classes.data || [];
  const classesOf = (t) => classList.filter((c) => c.teachers.some((x) => x.id === t.id));

  const setStatus = async (u, status) => {
    try { await api.patch(`/users/${u.id}/status`, { status }); toast(`${u.name} is now ${status.toLowerCase()}.`); onChange(); }
    catch (x) { toast(x.message, 'bad'); }
  };

  return (
    <>
      <section className="card">
        <div className="row spread">
          <h2>Teachers ({teachers.length})</h2>
          <div className="row">
            <button className="btn sm" onClick={() => setModal({ type: 'newTeacher' })}>Add teacher</button>
            <Link className="btn ghost sm" to="/users">Manage users</Link>
          </div>
        </div>
        {users.loading && !users.data ? <Loading /> : users.error ? <ErrorBox error={users.error} retry={users.reload} /> :
          teachers.length === 0 ? <Empty>No teachers yet. Add one, or approve a registration under Users.</Empty> : (
            <div className="tbl-wrap"><table className="tbl">
              <thead><tr><th>Teacher</th><th>Status</th><th>Classes</th><th /></tr></thead>
              <tbody>
                {teachers.map((t) => {
                  const mine = classesOf(t);
                  return (
                    <tr key={t.id}>
                      <td>{t.name}<br /><small>{t.email}</small></td>
                      <td><Badge kind={statusKind(t.status)}>{t.status}</Badge></td>
                      <td>{mine.length ? mine.map((c) => <Badge key={c.id} kind="info">{c.code} {c.section}</Badge>) : <small>no classes yet</small>}</td>
                      <td className="right">
                        {t.status === 'ACTIVE' && <button className="btn primary sm" onClick={() => setModal({ type: 'teacherClasses', teacher: t })}>Assign classes</button>}
                        {t.status === 'PENDING' && <>
                          <button className="btn primary sm" onClick={() => setStatus(t, 'ACTIVE')}>Approve</button>{' '}
                          <button className="btn danger sm" onClick={() => setStatus(t, 'DISABLED')}>Reject</button></>}
                      </td>
                    </tr>
                  );
                })}
              </tbody>
            </table></div>
          )}
      </section>

      <section className="card">
        <div className="row spread">
          <h2>Classes ({classList.length})</h2>
          <button className="btn sm" onClick={() => setModal({ type: 'newClass' })}>New class</button>
        </div>
        {classes.loading && !classes.data ? <Loading /> : classes.error ? <ErrorBox error={classes.error} retry={classes.reload} /> :
          classList.length === 0 ? <Empty>No classes yet. Create one, then assign a teacher and students.</Empty> : (
            <div className="tbl-wrap"><table className="tbl">
              <thead><tr><th>Class</th><th>Teachers</th><th>Students</th><th /></tr></thead>
              <tbody>
                {classList.map((c) => (
                  <tr key={c.id}>
                    <td><Link to={`/classes/${c.id}`}>{c.code} {c.section}</Link><br /><small>{c.name}</small></td>
                    <td>{c.teachers.length ? c.teachers.map((t) => t.name).join(', ') : <Badge kind="warn">No teacher</Badge>}</td>
                    <td>{c.studentCount}</td>
                    <td className="right">
                      <button className="btn sm" onClick={() => setModal({ type: 'classTeachers', cls: c })}>Assign teacher</button>{' '}
                      <button className="btn sm" onClick={() => setModal({ type: 'classStudents', cls: c })}>Add students</button>
                    </td>
                  </tr>
                ))}
              </tbody>
            </table></div>
          )}
      </section>

      {modal?.type === 'newTeacher' && <CreateUser defaultRole="TEACHER" onClose={() => setModal(null)} onDone={onChange} />}
      {modal?.type === 'newClass' && <ClassForm onClose={() => setModal(null)} onDone={onChange} />}
      {modal?.type === 'teacherClasses' && <AssignClassesToTeacher teacher={modal.teacher} classes={classList} onClose={() => setModal(null)} onDone={onChange} />}
      {modal?.type === 'classTeachers' && <AssignTeachers cls={modal.cls} onClose={() => setModal(null)} onDone={onChange} />}
      {modal?.type === 'classStudents' && <AddStudents cls={modal.cls} onClose={() => setModal(null)} onDone={onChange} />}
    </>
  );
}

export default function Dashboard() {
  const { user, isAdmin } = useAuth();
  const stats = useAsync(() => (isAdmin ? api.get('/reports/dashboard') : Promise.resolve(null)), [isAdmin]);
  const classes = useAsync(() => api.get('/classes'), []);
  const sessions = useAsync(() => api.get('/sessions'), []);
  const users = useAsync(() => (isAdmin ? api.get('/users') : Promise.resolve([])), [isAdmin]);
  const refresh = () => { classes.reload(); users.reload(); stats.reload(); };
  const { take, busyId } = useTakeAttendance();

  return (
    <div className="stack">
      <PageHead title={`Hello, ${user.name.split(' ')[0]}`} sub="Here is what is happening today.">
        {isAdmin && <Link className="btn primary" to="/students/enroll">Enroll student</Link>}
        {!isAdmin && classes.data?.length === 1 && (
          <button className="btn primary" disabled={busyId === classes.data[0].id} onClick={() => take(classes.data[0])}>Take attendance</button>
        )}
      </PageHead>

      {isAdmin && stats.data && (
        <div className="grid cols-4">
          <div className="card stat"><div className="num">{stats.data.classes}</div><div className="lbl">Active classes</div></div>
          <div className="card stat"><div className="num">{stats.data.enrolledStudents}</div><div className="lbl">Students with face enrolled</div></div>
          <div className="card stat"><div className="num">{stats.data.sessionsToday}</div><div className="lbl">Sessions today</div></div>
          <div className="card stat"><div className="num">{stats.data.averageAttendance30d == null ? '—' : `${stats.data.averageAttendance30d}%`}</div><div className="lbl">Average attendance, 30 days</div></div>
        </div>
      )}
      {stats.error && <ErrorBox error={stats.error} retry={stats.reload} />}

      {isAdmin && <AdminBlocks classes={classes} users={users} onChange={refresh} />}

      <div className="grid cols-2">
        {!isAdmin && (
          <section className="card">
            <h2>Your classes</h2>
            {classes.loading && !classes.data ? <Loading /> : classes.error ? <ErrorBox error={classes.error} retry={classes.reload} /> :
              classes.data.length === 0 ? <Empty>No classes are assigned to you yet. Ask an administrator.</Empty> : (
                <div className="tbl-wrap"><table className="tbl"><tbody>
                  {classes.data.slice(0, 8).map((c) => (
                    <tr key={c.id}>
                      <td><Link to={`/classes/${c.id}`}>{c.code} {c.section}</Link><br /><small>{c.name}</small></td>
                      <td className="right">
                        <small>{c.studentCount} students</small>{' '}
                        <button className="btn primary sm" disabled={busyId === c.id} onClick={() => take(c)}>{busyId === c.id ? 'Opening…' : 'Take attendance'}</button>
                      </td>
                    </tr>
                  ))}
                </tbody></table></div>
              )}
          </section>
        )}

        <section className="card">
          <h2>Recent sessions</h2>
          {sessions.loading && !sessions.data ? <Loading /> : sessions.error ? <ErrorBox error={sessions.error} retry={sessions.reload} /> :
            sessions.data.length === 0 ? <Empty>No sessions yet. Open a class and start one.</Empty> : (
              <div className="tbl-wrap"><table className="tbl"><tbody>
                {sessions.data.slice(0, 8).map((s) => (
                  <tr key={s.id}>
                    <td><Link to={`/sessions/${s.id}`}>{s.classCode}</Link><br /><small>{fmtDT(s.startsAt)}</small></td>
                    <td className="right"><Badge kind={statusKind(s.status)}>{s.status}</Badge></td>
                  </tr>
                ))}
              </tbody></table></div>
            )}
        </section>
      </div>

      {!isAdmin && <SheetsCard />}
    </div>
  );
}

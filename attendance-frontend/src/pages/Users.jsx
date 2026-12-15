import { useState } from 'react';
import { api } from '../api.js';
import { useAuth } from '../auth.jsx';
import { Badge, Empty, ErrorBox, Field, Loading, Modal, PageHead, statusKind, useAsync, useToast } from '../ui.jsx';

export function CreateUser({ onClose, onDone, defaultRole = 'TEACHER' }) {
  const toast = useToast();
  const [f, setF] = useState({ name: '', email: '', password: '', role: defaultRole });
  const [busy, setBusy] = useState(false);
  const set = (k) => (e) => setF({ ...f, [k]: e.target.value });
  const submit = async (e) => {
    e.preventDefault(); setBusy(true);
    try { await api.post('/users', f); toast('User created.'); onDone(); onClose(); }
    catch (x) { toast(x.message, 'bad'); } finally { setBusy(false); }
  };
  return (
    <Modal title="Create user" onClose={onClose}>
      <form onSubmit={submit}>
        <Field label="Full name"><input className="input" value={f.name} onChange={set('name')} required /></Field>
        <Field label="Email"><input className="input" type="email" value={f.email} onChange={set('email')} required /></Field>
        <Field label="Temporary password" hint="At least 8 characters. Ask them to change it after logging in."><input className="input" type="password" minLength={8} value={f.password} onChange={set('password')} required /></Field>
        <Field label="Role"><select className="input" value={f.role} onChange={set('role')}><option value="TEACHER">Teacher</option><option value="ADMIN">Admin</option></select></Field>
        <div className="modal-actions"><button type="button" className="btn ghost" onClick={onClose}>Cancel</button><button className="btn primary" disabled={busy}>Create</button></div>
      </form>
    </Modal>
  );
}

function ResetPassword({ target, onClose }) {
  const toast = useToast();
  const [pw, setPw] = useState('');
  const submit = async (e) => {
    e.preventDefault();
    try { await api.post(`/users/${target.id}/reset-password`, { newPassword: pw }); toast('Password reset.'); onClose(); }
    catch (x) { toast(x.message, 'bad'); }
  };
  return (
    <Modal title={`Reset password: ${target.name}`} onClose={onClose}>
      <form onSubmit={submit}>
        <Field label="New password"><input className="input" type="password" minLength={8} maxLength={72} value={pw} onChange={(e) => setPw(e.target.value)} required /></Field>
        <div className="modal-actions"><button type="button" className="btn ghost" onClick={onClose}>Cancel</button><button className="btn primary">Reset</button></div>
      </form>
    </Modal>
  );
}

export default function Users() {
  const { user: me } = useAuth();
  const toast = useToast();
  const { data, error, loading, reload } = useAsync(() => api.get('/users'), []);
  const [creating, setCreating] = useState(false);
  const [resetFor, setResetFor] = useState(null);

  const setStatus = async (u, status) => {
    try { await api.patch(`/users/${u.id}/status`, { status }); toast(`${u.name} is now ${status.toLowerCase()}.`); reload(); }
    catch (x) { toast(x.message, 'bad'); }
  };

  if (loading && !data) return <Loading />;
  if (error) return <ErrorBox error={error} retry={reload} />;
  const pending = data.filter((u) => u.status === 'PENDING');

  return (
    <div className="stack">
      <PageHead title="Users" sub="Approve teachers and manage accounts.">
        <button className="btn primary" onClick={() => setCreating(true)}>Create user</button>
      </PageHead>

      {pending.length > 0 && (
        <section className="card">
          <h2>Waiting for approval ({pending.length})</h2>
          <div className="tbl-wrap"><table className="tbl"><tbody>
            {pending.map((u) => (
              <tr key={u.id}>
                <td>{u.name}<br /><small>{u.email}</small></td>
                <td className="right">
                  <button className="btn primary sm" onClick={() => setStatus(u, 'ACTIVE')}>Approve</button>{' '}
                  <button className="btn danger sm" onClick={() => setStatus(u, 'DISABLED')}>Reject</button>
                </td>
              </tr>
            ))}
          </tbody></table></div>
        </section>
      )}

      <section className="card">
        <h2>All users</h2>
        {data.length === 0 ? <Empty>No users.</Empty> : (
          <div className="tbl-wrap"><table className="tbl">
            <thead><tr><th>Name</th><th>Email</th><th>Role</th><th>Status</th><th /></tr></thead>
            <tbody>
              {data.map((u) => (
                <tr key={u.id}>
                  <td>{u.name}</td><td>{u.email}</td>
                  <td><Badge kind={statusKind(u.role)}>{u.role}</Badge></td>
                  <td><Badge kind={statusKind(u.status)}>{u.status}</Badge></td>
                  <td className="right">
                    <button className="btn ghost sm" onClick={() => setResetFor(u)}>Reset password</button>{' '}
                    {u.id !== me.id && (u.status === 'ACTIVE'
                      ? <button className="btn danger sm" onClick={() => setStatus(u, 'DISABLED')}>Disable</button>
                      : <button className="btn sm" onClick={() => setStatus(u, 'ACTIVE')}>Enable</button>)}
                  </td>
                </tr>
              ))}
            </tbody>
          </table></div>
        )}
      </section>

      {creating && <CreateUser onClose={() => setCreating(false)} onDone={reload} />}
      {resetFor && <ResetPassword target={resetFor} onClose={() => setResetFor(null)} />}
    </div>
  );
}

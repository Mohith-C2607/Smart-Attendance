import { useState } from 'react';
import { Link } from 'react-router-dom';
import { api } from '../api.js';
import { Field } from '../ui.jsx';

export default function Register() {
  const [f, setF] = useState({ name: '', email: '', password: '' });
  const [err, setErr] = useState('');
  const [done, setDone] = useState('');
  const [busy, setBusy] = useState(false);
  const set = (k) => (e) => setF({ ...f, [k]: e.target.value });

  const submit = async (e) => {
    e.preventDefault();
    setBusy(true); setErr('');
    try { const r = await api.post('/auth/register', { ...f, name: f.name.trim(), email: f.email.trim() }); setDone(r.message); }
    catch (x) { setErr(x.message); }
    finally { setBusy(false); }
  };

  return (
    <div className="auth">
      <form className="card" onSubmit={submit}>
        <div className="brand"><div className="brand-mark">AR</div><span>Smart Attendance</span></div>
        <h1>Teacher registration</h1>
        {done ? (
          <>
            <div className="notice" style={{ margin: '14px 0' }}>{done}</div>
            <Link className="btn primary block" to="/login">Back to login</Link>
          </>
        ) : (
          <>
            <p className="muted" style={{ marginTop: 0 }}>An administrator must approve your account before you can log in.</p>
            {err && <div className="errbox" role="alert" style={{ marginBottom: 14 }}>{err}</div>}
            <Field label="Full name"><input className="input" value={f.name} onChange={set('name')} maxLength={120} required /></Field>
            <Field label="Email"><input className="input" type="email" value={f.email} onChange={set('email')} required /></Field>
            <Field label="Password" hint="At least 8 characters."><input className="input" type="password" autoComplete="new-password" minLength={8} maxLength={72} value={f.password} onChange={set('password')} required /></Field>
            <button className="btn primary block" disabled={busy}>{busy ? 'Sending…' : 'Request account'}</button>
            <p className="muted" style={{ textAlign: 'center', marginBottom: 0 }}>Already approved? <Link to="/login">Log in</Link></p>
          </>
        )}
      </form>
    </div>
  );
}

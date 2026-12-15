import { useState } from 'react';
import { Link, Navigate, useLocation } from 'react-router-dom';
import { useAuth } from '../auth.jsx';
import { Field } from '../ui.jsx';

export default function Login() {
  const { user, login } = useAuth();
  const loc = useLocation();
  const [email, setEmail] = useState('');
  const [password, setPassword] = useState('');
  const [err, setErr] = useState('');
  const [busy, setBusy] = useState(false);

  if (user) return <Navigate to={loc.state?.from || '/'} replace />;

  const submit = async (e) => {
    e.preventDefault();
    setBusy(true); setErr('');
    try { await login(email.trim(), password); }
    catch (x) { setErr(x.message); }
    finally { setBusy(false); }
  };

  return (
    <div className="auth">
      <form className="card" onSubmit={submit}>
        <div className="brand"><div className="brand-mark">AR</div><span>Smart Attendance</span></div>
        <h1>Welcome back</h1>
        <p className="muted" style={{ marginTop: 0 }}>Log in to take and review attendance.</p>
        {err && <div className="errbox" role="alert" style={{ marginBottom: 14 }}>{err}</div>}
        <Field label="Email"><input className="input" type="email" autoComplete="username" value={email} onChange={(e) => setEmail(e.target.value)} required /></Field>
        <Field label="Password"><input className="input" type="password" autoComplete="current-password" value={password} onChange={(e) => setPassword(e.target.value)} required /></Field>
        <button className="btn primary block" disabled={busy}>{busy ? 'Logging in…' : 'Log in'}</button>
        <p className="muted" style={{ textAlign: 'center', marginBottom: 0 }}>Teacher without an account? <Link to="/register">Register</Link></p>
      </form>
    </div>
  );
}

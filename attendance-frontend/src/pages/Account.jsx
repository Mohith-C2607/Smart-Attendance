import { useState } from 'react';
import { api } from '../api.js';
import { useAuth } from '../auth.jsx';
import { Field, PageHead, useToast } from '../ui.jsx';

export default function Account() {
  const { user } = useAuth();
  const toast = useToast();
  const [cur, setCur] = useState('');
  const [next, setNext] = useState('');
  const [busy, setBusy] = useState(false);

  const submit = async (e) => {
    e.preventDefault();
    setBusy(true);
    try {
      await api.post('/auth/change-password', { currentPassword: cur, newPassword: next });
      toast('Password changed.'); setCur(''); setNext('');
    } catch (x) { toast(x.message, 'bad'); } finally { setBusy(false); }
  };

  return (
    <div className="stack">
      <PageHead title="Account" sub={`${user.name} · ${user.email}`} />
      <form className="card" style={{ maxWidth: 460 }} onSubmit={submit}>
        <h2>Change password</h2>
        <Field label="Current password"><input className="input" type="password" autoComplete="current-password" value={cur} onChange={(e) => setCur(e.target.value)} required /></Field>
        <Field label="New password" hint="At least 8 characters."><input className="input" type="password" autoComplete="new-password" minLength={8} maxLength={72} value={next} onChange={(e) => setNext(e.target.value)} required /></Field>
        <button className="btn primary" disabled={busy}>{busy ? 'Saving…' : 'Change password'}</button>
      </form>
    </div>
  );
}

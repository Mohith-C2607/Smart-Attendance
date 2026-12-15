import { createContext, useCallback, useContext, useEffect, useState } from 'react';

// ---- toasts
const ToastCtx = createContext(() => {});
export const useToast = () => useContext(ToastCtx);

export function ToastProvider({ children }) {
  const [items, setItems] = useState([]);
  const push = useCallback((message, kind = 'ok') => {
    const id = Math.random();
    setItems((l) => [...l, { id, message, kind }]);
    setTimeout(() => setItems((l) => l.filter((i) => i.id !== id)), 5000);
  }, []);
  return (
    <ToastCtx.Provider value={push}>
      {children}
      <div className="toasts" role="status" aria-live="polite">
        {items.map((i) => <div key={i.id} className={`toast ${i.kind}`}>{i.message}</div>)}
      </div>
    </ToastCtx.Provider>
  );
}

// ---- modal
export function Modal({ title, onClose, children, wide }) {
  useEffect(() => {
    const h = (e) => e.key === 'Escape' && onClose();
    window.addEventListener('keydown', h);
    return () => window.removeEventListener('keydown', h);
  }, [onClose]);
  return (
    <div className="overlay" onMouseDown={(e) => e.target === e.currentTarget && onClose()}>
      <div className={`modal ${wide ? 'wide' : ''}`} role="dialog" aria-modal="true" aria-label={title}>
        <div className="modal-head">
          <h3>{title}</h3>
          <button className="btn ghost icon" onClick={onClose} aria-label="Close">✕</button>
        </div>
        {children}
      </div>
    </div>
  );
}

// ---- data loading: keeps the previous data visible while reloading
export function useAsync(fn, deps = []) {
  const [state, setState] = useState({ data: null, error: null, loading: true });
  const [tick, setTick] = useState(0);
  useEffect(() => {
    let live = true;
    setState((s) => ({ ...s, loading: true, error: null }));
    fn().then((data) => live && setState({ data, error: null, loading: false }))
        .catch((error) => live && setState({ data: null, error, loading: false }));
    return () => { live = false; };
    // eslint-disable-next-line react-hooks/exhaustive-deps
  }, [...deps, tick]);
  return { ...state, reload: useCallback(() => setTick((t) => t + 1), []) };
}

// ---- small pieces
export const Badge = ({ kind = 'neutral', children }) => <span className={`badge ${kind}`}>{children}</span>;

const KINDS = {
  PRESENT: 'ok', LATE: 'warn', ABSENT: 'bad', EXCUSED: 'info', ACTIVE: 'ok', PENDING: 'warn', DISABLED: 'bad',
  CURRENT: 'ok', OUTDATED: 'warn', NONE: 'neutral', OPEN: 'info', FINALIZED: 'ok', ADMIN: 'info', TEACHER: 'neutral',
};
export const statusKind = (s) => KINDS[s] || 'neutral';

export const fmtDT = (v) => (v ? new Date(v).toLocaleString([], { dateStyle: 'medium', timeStyle: 'short' }) : '—');
export const fmtPct = (v) => (v == null ? '—' : `${v.toFixed(1)}%`);

export function Field({ label, hint, children }) {
  return <label className="field"><span>{label}</span>{children}{hint && <small>{hint}</small>}</label>;
}
export const Loading = () => <div className="loading">Loading…</div>;
export const ErrorBox = ({ error, retry }) => (
  <div className="errbox" role="alert">
    {error?.message || 'Something went wrong.'}{' '}
    {retry && <button className="btn ghost sm" onClick={retry}>Retry</button>}
  </div>
);
export const Empty = ({ children }) => <div className="empty">{children}</div>;

export function PageHead({ title, sub, children }) {
  return (
    <div className="page-head">
      <div><h1>{title}</h1>{sub && <div className="sub">{sub}</div>}</div>
      <div className="row">{children}</div>
    </div>
  );
}

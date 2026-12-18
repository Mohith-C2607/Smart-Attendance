import { useState } from 'react';
import { Link } from 'react-router-dom';
import { api, download } from '../api.js';
import { Badge, Empty, ErrorBox, Loading, fmtDT, statusKind, useAsync, useToast } from '../ui.jsx';

/** The teacher's saved Excel attendance sheets: download again later, or update after changes. */
export default function SheetsCard() {
  const toast = useToast();
  const { data, error, loading, reload } = useAsync(() => api.get('/sheets'), []);
  const [busy, setBusy] = useState(null);
  const [all, setAll] = useState(false);

  const exportSheet = async (s) => {
    setBusy(s.sessionId);
    try {
      const saved = await api.post(`/sheets/session/${s.sessionId}`);
      await download(`/sheets/session/${s.sessionId}/file`, saved.fileName);
      toast('Excel sheet saved and downloaded.');
      reload();
    } catch (x) { toast(x.message, 'bad'); } finally { setBusy(null); }
  };

  const getSheet = async (s) => {
    setBusy(s.sessionId);
    try { await download(`/sheets/session/${s.sessionId}/file`, s.fileName); }
    catch (x) { toast(x.message, 'bad'); } finally { setBusy(null); }
  };

  const rows = data ? (all ? data : data.slice(0, 8)) : [];
  return (
    <section className="card">
      <h2>Attendance sheets (Excel)</h2>
      {loading && !data ? <Loading /> : error ? <ErrorBox error={error} retry={reload} /> :
        data.length === 0 ? <Empty>Sheets appear here once you have taken attendance. Open a session and choose Export Excel.</Empty> : (
          <>
            <div className="tbl-wrap"><table className="tbl">
              <thead><tr><th>Class</th><th>Date</th><th>Present</th><th>Session</th><th>Excel sheet</th><th /></tr></thead>
              <tbody>
                {rows.map((s) => (
                  <tr key={s.sessionId}>
                    <td><strong>{s.classCode} {s.section}</strong><br /><small>{s.className}</small></td>
                    <td>{fmtDT(s.startsAt)}</td>
                    <td>{s.present} / {s.enrolled}</td>
                    <td><Badge kind={statusKind(s.status)}>{s.status}</Badge></td>
                    <td>{s.savedAt ? <small>Saved {fmtDT(s.savedAt)}</small> : <small className="muted">Not exported yet</small>}</td>
                    <td className="right">
                      <Link className="btn ghost sm" to={`/sessions/${s.sessionId}`}>View</Link>{' '}
                      {s.savedAt ? (
                        <>
                          <button className="btn primary sm" disabled={busy === s.sessionId} onClick={() => getSheet(s)}>Download</button>{' '}
                          <button className="btn ghost sm" disabled={busy === s.sessionId} onClick={() => exportSheet(s)} title="Rebuild the sheet from the current attendance">Update</button>
                        </>
                      ) : (
                        <button className="btn primary sm" disabled={busy === s.sessionId} onClick={() => exportSheet(s)}>{busy === s.sessionId ? 'Exporting…' : 'Export Excel'}</button>
                      )}
                    </td>
                  </tr>
                ))}
              </tbody>
            </table></div>
            {data.length > 8 && <div style={{ marginTop: 10 }}><button className="btn ghost sm" onClick={() => setAll(!all)}>{all ? 'Show fewer' : `Show all ${data.length}`}</button></div>}
            <p className="muted" style={{ marginBottom: 0 }}>A saved sheet is a snapshot from when it was exported. After changing attendance, choose Update.</p>
          </>
        )}
    </section>
  );
}

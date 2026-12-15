import { useState } from 'react';
import { Link, useParams } from 'react-router-dom';
import { api, download } from '../api.js';
import { Badge, Empty, ErrorBox, Field, Loading, PageHead, fmtPct, useAsync, useToast } from '../ui.jsx';

const iso = (d) => new Date(d.getTime() - d.getTimezoneOffset() * 60000).toISOString().slice(0, 10);

export default function Report() {
  const { id } = useParams();
  const toast = useToast();
  const today = new Date();
  const [from, setFrom] = useState(iso(new Date(today.getTime() - 30 * 86400000)));
  const [to, setTo] = useState(iso(today));
  const [min, setMin] = useState('75');
  const qs = (format) => `from=${from}&to=${to}&min=${encodeURIComponent(min || 75)}&format=${format}`;
  const { data, error, loading, reload } = useAsync(() => api.get(`/reports/classes/${id}?${qs('json')}`), [id, from, to, min]);

  const exportAs = async (format) => {
    try { await download(`/reports/classes/${id}?${qs(format)}`, `attendance-${from}-${to}.${format}`); }
    catch (x) { toast(x.message, 'bad'); }
  };

  return (
    <div className="stack">
      <PageHead title="Attendance report" sub={data ? `${data.classCode} · ${data.className}` : ''}>
        <Link className="btn ghost" to={`/classes/${id}`}>Back to class</Link>
        <button className="btn" onClick={() => exportAs('csv')}>Export CSV</button>
        <button className="btn primary" onClick={() => exportAs('pdf')}>Export PDF</button>
      </PageHead>

      <section className="card">
        <div className="row">
          <Field label="From"><input className="input" type="date" value={from} max={to} onChange={(e) => setFrom(e.target.value)} /></Field>
          <Field label="To"><input className="input" type="date" value={to} min={from} onChange={(e) => setTo(e.target.value)} /></Field>
          <Field label="Minimum %"><input className="input" type="number" min="0" max="100" value={min} onChange={(e) => setMin(e.target.value)} style={{ width: 110 }} /></Field>
        </div>
        <p className="muted" style={{ margin: 0 }}>Only finalized sessions count. Late counts as attended; excused sessions are left out.</p>
      </section>

      <section className="card">
        {loading && !data ? <Loading /> : error ? <ErrorBox error={error} retry={reload} /> : (
          <>
            <p style={{ marginTop: 0 }}><strong>{data.sessions}</strong> finalized session(s) · minimum <strong>{data.minPercentage}%</strong> · {data.rows.filter((r) => r.belowMinimum).length} student(s) below</p>
            {data.rows.length === 0 ? <Empty>No students.</Empty> : (
              <div className="tbl-wrap"><table className="tbl">
                <thead><tr><th>Roll no</th><th>Name</th><th>Present</th><th>Late</th><th>Excused</th><th>Absent</th><th>Attendance</th></tr></thead>
                <tbody>
                  {data.rows.map((r) => (
                    <tr key={r.studentId} className={r.belowMinimum ? 'below' : ''}>
                      <td>{r.rollNo}</td><td>{r.name}</td><td>{r.present}</td><td>{r.late}</td><td>{r.excused}</td><td>{r.absent}</td>
                      <td>
                        {r.percentage != null && <span className={`bar ${r.belowMinimum ? 'low' : ''}`}><i style={{ width: `${Math.min(r.percentage, 100)}%` }} /></span>}
                        {fmtPct(r.percentage)} {r.belowMinimum && <Badge kind="bad">Below</Badge>}
                      </td>
                    </tr>
                  ))}
                </tbody>
              </table></div>
            )}
          </>
        )}
      </section>
    </div>
  );
}

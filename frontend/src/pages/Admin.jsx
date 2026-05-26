import { useEffect, useState } from 'react';
import api from '../services/api.js';

export default function Admin() {
  const [data, setData] = useState(null);
  const [page, setPage] = useState(0);
  const [loading, setLoading] = useState(false);
  const [error, setError] = useState(null);

  const load = async () => {
    setLoading(true);
    try {
      const r = await api.get('/api/admin/flagged', { params: { page, size: 20 } });
      setData(r.data);
      setError(null);
    } catch (e) {
      setError(e.response?.data?.message || 'Failed to load');
    } finally {
      setLoading(false);
    }
  };

  useEffect(() => { load(); }, [page]);

  const review = async (id) => {
    try {
      await api.post(`/api/admin/transactions/${id}/review`);
      load();
    } catch (e) {
      setError(e.response?.data?.message || 'Review failed');
    }
  };

  return (
    <div className="container">
      <h1>Flagged transactions</h1>
      <div className="card">
        {loading && <span className="spinner" />}
        {error && <div className="error">{error}</div>}
        <table>
          <thead>
            <tr><th>When</th><th>Sender</th><th>Receiver</th><th>Amount</th><th>Score</th><th>Reason</th><th>Reviewed</th><th></th></tr>
          </thead>
          <tbody>
            {(data?.content ?? []).map((t) => (
              <tr key={t.id}>
                <td>{new Date(t.createdAt).toLocaleString()}</td>
                <td style={{ fontFamily: 'monospace', fontSize: 11 }}>{t.senderId?.slice(0, 8)}…</td>
                <td style={{ fontFamily: 'monospace', fontSize: 11 }}>{t.receiverId?.slice(0, 8)}…</td>
                <td>${Number(t.amount).toFixed(2)}</td>
                <td>{t.fraudScore != null ? t.fraudScore.toFixed(2) : '—'}</td>
                <td style={{ maxWidth: 380 }}>{t.fraudReason}</td>
                <td>{t.reviewed ? '✓' : '—'}</td>
                <td>
                  {!t.reviewed && <button className="btn" onClick={() => review(t.id)}>Mark Reviewed</button>}
                </td>
              </tr>
            ))}
            {(!data?.content || data.content.length === 0) && (
              <tr><td colSpan="8" className="muted">No flagged transactions.</td></tr>
            )}
          </tbody>
        </table>
        {data && (
          <div className="row" style={{ marginTop: 12, justifyContent: 'space-between' }}>
            <button className="btn secondary" disabled={page === 0} onClick={() => setPage(Math.max(0, page - 1))}>Prev</button>
            <span className="muted">Page {page + 1} of {Math.max(1, data.totalPages || 1)}</span>
            <button className="btn secondary" disabled={page + 1 >= data.totalPages} onClick={() => setPage(page + 1)}>Next</button>
          </div>
        )}
      </div>
    </div>
  );
}

import { useEffect, useState } from 'react';
import { useParams } from 'react-router-dom';
import { useDispatch, useSelector } from 'react-redux';
import { fetchTransactionDetail } from '../store/transactionSlice.js';
import api from '../services/api.js';

export default function TransactionDetail() {
  const { id } = useParams();
  const dispatch = useDispatch();
  const detail = useSelector((s) => s.transactions.detail);
  const [emailStatus, setEmailStatus] = useState(null);
  const [pdfStatus, setPdfStatus] = useState(null);

  useEffect(() => { dispatch(fetchTransactionDetail(id)); }, [dispatch, id]);

  if (!detail || detail.transaction.id !== id) {
    return <div className="container"><div className="card"><span className="spinner" /> Loading...</div></div>;
  }

  const { transaction: t, ledgerEntries } = detail;

  const resendEmail = async () => {
    setEmailStatus({ loading: true });
    try {
      await api.post(`/api/transactions/${id}/resend-receipt`);
      setEmailStatus({ ok: true });
    } catch (e) {
      setEmailStatus({ error: e.response?.data?.message || 'Failed' });
    }
  };

  const downloadPdf = async () => {
    setPdfStatus({ loading: true });
    try {
      const resp = await api.get(`/api/transactions/${id}/export`, { responseType: 'blob' });
      const url = window.URL.createObjectURL(new Blob([resp.data], { type: 'application/pdf' }));
      const link = document.createElement('a');
      link.href = url;
      link.download = `receipt-${id}.pdf`;
      document.body.appendChild(link);
      link.click();
      link.remove();
      window.URL.revokeObjectURL(url);
      setPdfStatus({ ok: true });
    } catch (e) {
      setPdfStatus({ error: e.response?.data?.message || 'Failed' });
    }
  };

  const formatAmount = (amount, currency) => `${Number(amount).toFixed(2)} ${currency || 'USD'}`;
  const originalDiffers = t.originalCurrency && t.originalCurrency !== t.currency;

  return (
    <div className="container">
      <h1>Transaction</h1>
      {t.status === 'FLAGGED' && (
        <div className="warn-card" style={{ marginBottom: 16 }}>
          <strong>⚠ Flagged for review.</strong>
          <div style={{ marginTop: 6 }}>{t.fraudReason}</div>
          {t.fraudScore != null && <div className="muted" style={{ marginTop: 4 }}>Risk score: {t.fraudScore.toFixed(2)}</div>}
        </div>
      )}
      <div className="card">
        <div className="row" style={{ justifyContent: 'space-between' }}>
          <div>
            <div className="muted">ID</div>
            <div style={{ fontFamily: 'monospace' }}>{t.id}</div>
          </div>
          <span className={`status ${t.status}`}>{t.status}</span>
        </div>
        <div style={{ marginTop: 12 }}>
          <div className="muted">Amount</div>
          <div style={{ fontSize: 24, fontWeight: 700 }}>{formatAmount(t.amount, t.currency)}</div>
          {originalDiffers && (
            <div className="muted" style={{ marginTop: 4 }}>
              Originally {formatAmount(t.originalAmount, t.originalCurrency)}
            </div>
          )}
        </div>
        <div style={{ marginTop: 12 }}>
          <div className="muted">When</div>
          <div>{new Date(t.createdAt).toLocaleString()}</div>
        </div>
        <div style={{ marginTop: 12 }}>
          <div className="muted">Description</div>
          <div>{t.description || '—'}</div>
        </div>
        <div className="row" style={{ marginTop: 16, gap: 12 }}>
          <button className="btn secondary" onClick={resendEmail} disabled={emailStatus?.loading}>
            {emailStatus?.loading ? <span className="spinner" /> : 'Email receipt'}
          </button>
          <button className="btn" onClick={downloadPdf} disabled={pdfStatus?.loading}>
            {pdfStatus?.loading ? <span className="spinner" /> : 'Download PDF'}
          </button>
        </div>
        {emailStatus?.ok && <div className="muted" style={{ marginTop: 8 }}>Receipt email queued ✓</div>}
        {emailStatus?.error && <div className="error">{emailStatus.error}</div>}
        {pdfStatus?.error && <div className="error">{pdfStatus.error}</div>}
      </div>

      <div className="card">
        <h3 style={{ marginTop: 0 }}>Ledger entries</h3>
        <table>
          <thead><tr><th>Direction</th><th>Account</th><th>Amount</th><th>Balance after</th></tr></thead>
          <tbody>
            {ledgerEntries.map((e) => (
              <tr key={e.id}>
                <td>{e.direction}</td>
                <td style={{ fontFamily: 'monospace', fontSize: 12 }}>{e.accountId}</td>
                <td>{formatAmount(e.amount, t.currency)}</td>
                <td>{formatAmount(e.balanceAfter, t.currency)}</td>
              </tr>
            ))}
          </tbody>
        </table>
      </div>
    </div>
  );
}

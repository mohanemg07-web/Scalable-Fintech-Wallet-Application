import { useEffect, useState } from 'react';
import { useDispatch, useSelector } from 'react-redux';
import { Link, useNavigate } from 'react-router-dom';
import { fetchAccount, fetchBalance } from '../store/accountSlice.js';
import { fetchTransactions, createTransfer, clearTransferState } from '../store/transactionSlice.js';
import { formatMoney, currencySymbol } from '../utils/currency.js';

export default function Dashboard() {
  const dispatch = useDispatch();
  const navigate = useNavigate();
  const { account, balance } = useSelector((s) => s.account);
  const { list, transfer } = useSelector((s) => s.transactions);
  const [recipient, setRecipient] = useState('');
  const [amount, setAmount] = useState('');
  const [validationError, setValidationError] = useState(null);

  useEffect(() => {
    dispatch(fetchAccount());
    dispatch(fetchBalance());
    dispatch(fetchTransactions({ page: 0, size: 10 }));
    return () => { dispatch(clearTransferState()); };
  }, [dispatch]);

  const recent = list?.content?.slice(0, 10) ?? [];

  const submitQuickSend = async (e) => {
    e.preventDefault();
    setValidationError(null);
    const amt = parseFloat(amount);
    if (!recipient.includes('@')) return setValidationError('Enter a valid recipient email');
    if (!amt || amt <= 0) return setValidationError('Amount must be positive');
    if (balance != null && amt > parseFloat(balance)) return setValidationError('Amount exceeds your balance');
    const r = await dispatch(createTransfer({ recipientEmail: recipient, amount: amt, description: 'Quick send' }));
    if (r.meta.requestStatus === 'fulfilled') {
      setRecipient(''); setAmount('');
      dispatch(fetchBalance());
      dispatch(fetchTransactions({ page: 0, size: 10 }));
    }
  };

  return (
    <div className="container">
      <div className="card">
        <div className="muted">Balance</div>
        <div style={{ fontSize: 36, fontWeight: 700 }}>
          {balance != null
            ? `${currencySymbol(account?.currency || 'USD')}${Number(balance).toFixed(2)}`
            : '—'}{' '}
          <span className="muted" style={{ fontSize: 16 }}>{account?.currency || 'USD'}</span>
        </div>
      </div>

      <div className="card">
        <h3 style={{ marginTop: 0 }}>Quick send</h3>
        <form onSubmit={submitQuickSend}>
          <label className="label">Recipient email</label>
          <input className="input" type="email" value={recipient} onChange={(e) => setRecipient(e.target.value)} required />
          <label className="label">Amount (USD)</label>
          <input className="input" type="number" step="0.01" min="0" value={amount} onChange={(e) => setAmount(e.target.value)} required />
          {validationError && <div className="error">{validationError}</div>}
          {transfer.error && <div className="error">{transfer.error}</div>}
          <button className="btn" disabled={transfer.loading}>
            {transfer.loading ? <span className="spinner" /> : 'Send'}
          </button>
          <Link to="/send" style={{ marginLeft: 12 }}>Open full send form →</Link>
        </form>
      </div>

      <div className="card">
        <h3 style={{ marginTop: 0 }}>Recent transactions</h3>
        {recent.length === 0 && <div className="muted">No transactions yet.</div>}
        {recent.length > 0 && (
          <table>
            <thead><tr><th>When</th><th>Amount</th><th>Status</th><th>Description</th><th></th></tr></thead>
            <tbody>
              {recent.map((t) => (
                <tr key={t.id} onClick={() => navigate(`/transactions/${t.id}`)} style={{ cursor: 'pointer' }}>
                  <td>{new Date(t.createdAt).toLocaleString()}</td>
                  <td>{formatMoney(t.amount, t.currency)}</td>
                  <td><span className={`status ${t.status}`}>{t.status}</span></td>
                  <td>{t.description || '—'}</td>
                  <td>→</td>
                </tr>
              ))}
            </tbody>
          </table>
        )}
      </div>
    </div>
  );
}

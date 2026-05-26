import { useEffect, useMemo, useState } from 'react';
import { useDispatch, useSelector } from 'react-redux';
import { useNavigate } from 'react-router-dom';
import { createTransfer, clearTransferState } from '../store/transactionSlice.js';
import { fetchBalance } from '../store/accountSlice.js';
import { useDebounce } from '../hooks/useDebounce.js';
import { CURRENCIES, currencySymbol, formatMoney } from '../utils/currency.js';
import api from '../services/api.js';

function estimateRisk(amount, balance) {
  const amt = parseFloat(amount) || 0;
  const bal = parseFloat(balance) || 0;
  if (!amt) return { level: 'low', label: 'Low' };
  if (amt > 5000) return { level: 'high', label: 'High' };
  if (bal > 0 && amt > bal * 0.5) return { level: 'medium', label: 'Medium' };
  return { level: 'low', label: 'Low' };
}

export default function SendMoney() {
  const dispatch = useDispatch();
  const navigate = useNavigate();
  const { balance, account } = useSelector((s) => s.account);
  const { transfer } = useSelector((s) => s.transactions);
  const accountCurrency = account?.currency || 'USD';
  const [recipient, setRecipient] = useState('');
  const [amount, setAmount] = useState('');
  const [currency, setCurrency] = useState(accountCurrency);
  const [description, setDescription] = useState('');
  const [confirmOpen, setConfirmOpen] = useState(false);
  const [validationError, setValidationError] = useState(null);
  const [rates, setRates] = useState(null);
  const debouncedRecipient = useDebounce(recipient, 400);

  useEffect(() => () => dispatch(clearTransferState()), [dispatch]);
  useEffect(() => {
    api.get('/api/exchange-rates').then((r) => setRates(r.data.rates)).catch(() => {});
  }, []);

  const risk = useMemo(() => estimateRisk(amount, balance), [amount, balance]);
  const looksLikeEmail = debouncedRecipient.includes('@') && debouncedRecipient.includes('.');

  const convertedPreview = useMemo(() => {
    if (!rates || !amount || currency === accountCurrency) return null;
    const from = rates[currency];
    const to = rates[accountCurrency];
    if (!from || !to) return null;
    const debit = (parseFloat(amount) / Number(from)) * Number(to);
    return debit;
  }, [rates, amount, currency, accountCurrency]);

  const startConfirm = (e) => {
    e.preventDefault();
    setValidationError(null);
    const amt = parseFloat(amount);
    if (!recipient.includes('@')) return setValidationError('Enter a valid email');
    if (!amt || amt <= 0) return setValidationError('Amount must be positive');
    const accountDebit = convertedPreview != null ? convertedPreview : amt;
    if (balance != null && accountDebit > parseFloat(balance)) {
      return setValidationError(`Amount exceeds your balance (${formatMoney(balance, accountCurrency)})`);
    }
    setConfirmOpen(true);
  };

  const confirmSend = async () => {
    const r = await dispatch(createTransfer({
      recipientEmail: recipient,
      amount: parseFloat(amount),
      currency,
      description,
    }));
    setConfirmOpen(false);
    if (r.meta.requestStatus === 'fulfilled') {
      dispatch(fetchBalance());
      navigate(`/transactions/${r.payload.id}`);
    }
  };

  return (
    <div className="container" style={{ maxWidth: 520 }}>
      <h1>Send Money</h1>
      <div className="card">
        <form onSubmit={startConfirm}>
          <label className="label">Recipient email</label>
          <input className="input" type="email" value={recipient} onChange={(e) => setRecipient(e.target.value)} required />
          {debouncedRecipient && (
            <div className="muted" style={{ marginTop: -8, marginBottom: 12 }}>
              {looksLikeEmail ? `Will look up ${debouncedRecipient}` : 'Keep typing an email...'}
            </div>
          )}
          <div className="row" style={{ gap: 8 }}>
            <div style={{ flex: 2 }}>
              <label className="label">Amount</label>
              <input className="input" type="number" step="0.01" min="0" value={amount}
                     onChange={(e) => setAmount(e.target.value)} required />
            </div>
            <div style={{ flex: 1 }}>
              <label className="label">Currency</label>
              <select className="select" value={currency} onChange={(e) => setCurrency(e.target.value)}>
                {CURRENCIES.map((c) => <option key={c} value={c}>{c}</option>)}
              </select>
            </div>
          </div>
          {convertedPreview != null && (
            <div className="muted" style={{ marginTop: -4, marginBottom: 12 }}>
              You send {currencySymbol(currency)}{Number(amount).toFixed(2)} {currency} →
              {' '}your account will be debited {formatMoney(convertedPreview, accountCurrency)}
            </div>
          )}
          <label className="label">Description (optional)</label>
          <input className="input" value={description} onChange={(e) => setDescription(e.target.value)} />
          {validationError && <div className="error">{validationError}</div>}
          {transfer.error && <div className="error">{transfer.error}</div>}
          <button className="btn" type="submit">Continue</button>
        </form>
      </div>

      {confirmOpen && (
        <div className="modal-bg" onClick={() => setConfirmOpen(false)}>
          <div className="modal" onClick={(e) => e.stopPropagation()}>
            <h3 style={{ marginTop: 0 }}>Confirm transfer</h3>
            <div className="muted">To</div>
            <div style={{ fontWeight: 600, marginBottom: 12 }}>{recipient}</div>
            <div className="muted">Amount</div>
            <div style={{ fontWeight: 600, marginBottom: 4 }}>
              {currencySymbol(currency)}{Number(amount).toFixed(2)} {currency}
            </div>
            {convertedPreview != null && (
              <div className="muted" style={{ marginBottom: 12 }}>
                Debits {formatMoney(convertedPreview, accountCurrency)} from your account
              </div>
            )}
            <div className="muted">Estimated fraud risk</div>
            <div style={{ marginBottom: 16 }}>
              <span className={`status ${risk.level === 'high' ? 'FLAGGED' : risk.level === 'medium' ? 'PENDING' : 'COMPLETED'}`}>
                {risk.label}
              </span>
            </div>
            <div className="row" style={{ justifyContent: 'flex-end' }}>
              <button className="btn secondary" onClick={() => setConfirmOpen(false)}>Cancel</button>
              <button className="btn" onClick={confirmSend} disabled={transfer.loading}>
                {transfer.loading ? <span className="spinner" /> : 'Confirm and send'}
              </button>
            </div>
          </div>
        </div>
      )}
    </div>
  );
}

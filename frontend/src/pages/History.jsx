import { useEffect, useState } from 'react';
import { useDispatch, useSelector } from 'react-redux';
import { useNavigate } from 'react-router-dom';
import { fetchTransactions, searchTransactions, clearSearch } from '../store/transactionSlice.js';
import { formatMoney } from '../utils/currency.js';

export default function History() {
  const dispatch = useDispatch();
  const navigate = useNavigate();
  const { list, search } = useSelector((s) => s.transactions);
  const [page, setPage] = useState(0);
  const size = 20;
  const [query, setQuery] = useState('');

  useEffect(() => {
    if (!search.results) dispatch(fetchTransactions({ page, size }));
  }, [dispatch, page, search.results]);

  const submitSearch = (e) => {
    e.preventDefault();
    if (!query.trim()) {
      dispatch(clearSearch());
      dispatch(fetchTransactions({ page: 0, size }));
      return;
    }
    dispatch(searchTransactions({ query, page: 0, size }));
  };

  const onClear = () => {
    setQuery('');
    dispatch(clearSearch());
    dispatch(fetchTransactions({ page: 0, size }));
  };

  const activePage = search.results ?? list;
  const rows = activePage?.content ?? [];

  return (
    <div className="container">
      <h1>Transaction History</h1>

      <div className="card">
        <form onSubmit={submitSearch}>
          <div className="row">
            <input
              className="input"
              style={{ marginBottom: 0 }}
              placeholder='Try "transfers over $100 in the last 7 days"'
              value={query}
              onChange={(e) => setQuery(e.target.value)}
            />
            <button className="btn" type="submit">Search</button>
            {search.results && <button type="button" className="btn secondary" onClick={onClear}>Clear</button>}
          </div>
          {search.loading && (
            <div className="muted" style={{ marginTop: 10 }}>
              <span className="spinner" /> Searching with AI...
            </div>
          )}
          {!search.loading && search.parsedFilters && (
            <div style={{ marginTop: 10 }}>
              {search.aiFallback && <div className="muted">AI unavailable — showing keyword match on "{query}"</div>}
              {search.parsedFilters.chips?.map((c, i) => <span key={i} className="chip">{c}</span>)}
            </div>
          )}
        </form>
      </div>

      <div className="card">
        <table>
          <thead>
            <tr><th>When</th><th>Amount</th><th>Status</th><th>Description</th><th></th></tr>
          </thead>
          <tbody>
            {rows.map((t) => {
              const showOriginal = t.originalCurrency && t.originalCurrency !== t.currency;
              return (
                <tr key={t.id} onClick={() => navigate(`/transactions/${t.id}`)} style={{ cursor: 'pointer' }}>
                  <td>{new Date(t.createdAt).toLocaleString()}</td>
                  <td>
                    {formatMoney(t.amount, t.currency)}
                    {showOriginal && (
                      <div className="muted" style={{ fontSize: 11 }}>
                        ({formatMoney(t.originalAmount, t.originalCurrency)})
                      </div>
                    )}
                  </td>
                  <td><span className={`status ${t.status}`}>{t.status}</span></td>
                  <td>{t.description || '—'}</td>
                  <td>→</td>
                </tr>
              );
            })}
            {rows.length === 0 && <tr><td colSpan="5" className="muted">No results.</td></tr>}
          </tbody>
        </table>

        {!search.results && list && (
          <div className="row" style={{ marginTop: 12, justifyContent: 'space-between' }}>
            <button className="btn secondary" disabled={page === 0} onClick={() => setPage(Math.max(0, page - 1))}>Prev</button>
            <span className="muted">Page {page + 1} of {Math.max(1, list.totalPages || 1)}</span>
            <button className="btn secondary" disabled={list && page + 1 >= list.totalPages} onClick={() => setPage(page + 1)}>Next</button>
          </div>
        )}
      </div>
    </div>
  );
}

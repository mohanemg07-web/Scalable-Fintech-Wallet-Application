import { createSlice, createAsyncThunk } from '@reduxjs/toolkit';
import api from '../services/api.js';

export const fetchTransactions = createAsyncThunk('tx/list', async ({ page = 0, size = 20 } = {}) => {
  const r = await api.get('/api/transactions', { params: { page, size } });
  return r.data;
});

export const fetchTransactionDetail = createAsyncThunk('tx/detail', async (id) => {
  const r = await api.get(`/api/transactions/${id}`);
  return r.data;
});

export const searchTransactions = createAsyncThunk('tx/search', async ({ query, page = 0, size = 20 }) => {
  const r = await api.get('/api/transactions/search', { params: { q: query, page, size } });
  return r.data;
});

export const createTransfer = createAsyncThunk('tx/transfer', async (payload, { rejectWithValue }) => {
  try {
    const r = await api.post('/api/transfers', payload);
    return r.data;
  } catch (e) {
    return rejectWithValue(e.response?.data?.message || 'Transfer failed');
  }
});

const slice = createSlice({
  name: 'transactions',
  initialState: {
    list: null,
    detail: null,
    search: { results: null, parsedFilters: null, aiFallback: false, loading: false, error: null },
    transfer: { loading: false, error: null, last: null },
    loading: false,
    error: null,
  },
  reducers: {
    clearSearch(state) {
      state.search = { results: null, parsedFilters: null, aiFallback: false, loading: false, error: null };
    },
    clearTransferState(state) {
      state.transfer = { loading: false, error: null, last: null };
    },
  },
  extraReducers: (b) => {
    b.addCase(fetchTransactions.pending, (s) => { s.loading = true; s.error = null; })
     .addCase(fetchTransactions.fulfilled, (s, a) => { s.list = a.payload; s.loading = false; })
     .addCase(fetchTransactions.rejected, (s, a) => { s.loading = false; s.error = a.error?.message; })
     .addCase(fetchTransactionDetail.fulfilled, (s, a) => { s.detail = a.payload; })
     .addCase(searchTransactions.pending, (s) => { s.search.loading = true; s.search.error = null; })
     .addCase(searchTransactions.fulfilled, (s, a) => {
        s.search.loading = false;
        s.search.results = a.payload.results;
        s.search.parsedFilters = a.payload.parsedFilters;
        s.search.aiFallback = a.payload.aiFallback;
     })
     .addCase(searchTransactions.rejected, (s, a) => { s.search.loading = false; s.search.error = a.error?.message; })
     .addCase(createTransfer.pending, (s) => { s.transfer.loading = true; s.transfer.error = null; })
     .addCase(createTransfer.fulfilled, (s, a) => { s.transfer.loading = false; s.transfer.last = a.payload; })
     .addCase(createTransfer.rejected, (s, a) => { s.transfer.loading = false; s.transfer.error = a.payload; });
  },
});

export const { clearSearch, clearTransferState } = slice.actions;
export default slice.reducer;

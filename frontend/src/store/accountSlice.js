import { createSlice, createAsyncThunk } from '@reduxjs/toolkit';
import api from '../services/api.js';

export const fetchAccount = createAsyncThunk('account/fetch', async () => {
  const r = await api.get('/api/accounts/me');
  return r.data;
});

export const fetchBalance = createAsyncThunk('account/balance', async () => {
  const r = await api.get('/api/accounts/me/balance');
  return r.data.balance;
});

const slice = createSlice({
  name: 'account',
  initialState: {
    account: null,
    balance: null,
    loading: false,
    error: null,
  },
  reducers: {},
  extraReducers: (b) => {
    b.addCase(fetchAccount.pending, (s) => { s.loading = true; s.error = null; })
     .addCase(fetchAccount.fulfilled, (s, a) => { s.account = a.payload; s.balance = a.payload.balance; s.loading = false; })
     .addCase(fetchAccount.rejected, (s, a) => { s.loading = false; s.error = a.error?.message; })
     .addCase(fetchBalance.fulfilled, (s, a) => { s.balance = a.payload; });
  },
});

export default slice.reducer;

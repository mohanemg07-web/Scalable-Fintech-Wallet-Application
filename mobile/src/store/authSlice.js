import { createSlice, createAsyncThunk } from '@reduxjs/toolkit';
import axios from 'axios';
import Constants from 'expo-constants';
import * as secure from '../services/secureStorage';

const baseURL =
  Constants.expoConfig?.extra?.apiBaseUrl ||
  Constants.manifest?.extra?.apiBaseUrl ||
  'http://localhost:8080';

const persist = async (token, refresh, user) => {
  await secure.setItem('wallet.token', token);
  await secure.setItem('wallet.refresh', refresh);
  await secure.setItem('wallet.user', user ? JSON.stringify(user) : null);
};

export const hydrateFromSecureStore = createAsyncThunk('auth/hydrate', async () => {
  const token = await secure.getItem('wallet.token');
  const refresh = await secure.getItem('wallet.refresh');
  const userJson = await secure.getItem('wallet.user');
  let user = null;
  try { user = userJson ? JSON.parse(userJson) : null; } catch {}
  return { token, refresh, user };
});

export const loginThunk = createAsyncThunk('auth/login', async ({ email, password }, { rejectWithValue }) => {
  try {
    const r = await axios.post(`${baseURL}/auth/login`, { email, password });
    return r.data;
  } catch (e) {
    return rejectWithValue(e.response?.data?.message || 'Login failed');
  }
});

export const registerThunk = createAsyncThunk('auth/register', async ({ email, name, password }, { rejectWithValue }) => {
  try {
    const r = await axios.post(`${baseURL}/auth/register`, { email, name, password });
    return r.data;
  } catch (e) {
    return rejectWithValue(e.response?.data?.message || 'Registration failed');
  }
});

const slice = createSlice({
  name: 'auth',
  initialState: { token: null, refresh: null, user: null, loading: false, error: null },
  reducers: {
    logout(state) {
      state.token = null;
      state.refresh = null;
      state.user = null;
      persist(null, null, null);
    },
  },
  extraReducers: (b) => {
    const fulfill = (state, action) => {
      const { token, refreshToken, userId, email, name, role } = action.payload;
      const user = { userId, email, name, role };
      state.token = token;
      state.refresh = refreshToken;
      state.user = user;
      state.loading = false;
      state.error = null;
      persist(token, refreshToken, user);
    };
    b.addCase(hydrateFromSecureStore.fulfilled, (s, a) => {
      s.token = a.payload.token;
      s.refresh = a.payload.refresh;
      s.user = a.payload.user;
    })
     .addCase(loginThunk.pending, (s) => { s.loading = true; s.error = null; })
     .addCase(loginThunk.fulfilled, fulfill)
     .addCase(loginThunk.rejected, (s, a) => { s.loading = false; s.error = a.payload; })
     .addCase(registerThunk.pending, (s) => { s.loading = true; s.error = null; })
     .addCase(registerThunk.fulfilled, fulfill)
     .addCase(registerThunk.rejected, (s, a) => { s.loading = false; s.error = a.payload; });
  },
});

export const { logout } = slice.actions;
export default slice.reducer;

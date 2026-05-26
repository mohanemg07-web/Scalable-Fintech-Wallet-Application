import { createSlice, createAsyncThunk } from '@reduxjs/toolkit';
import axios from 'axios';

const baseURL = import.meta.env.VITE_API_BASE_URL || 'http://localhost:8080';

const storedToken = localStorage.getItem('wallet.token') || null;
const storedRefresh = localStorage.getItem('wallet.refresh') || null;
const storedUser = (() => {
  try { return JSON.parse(localStorage.getItem('wallet.user') || 'null'); } catch { return null; }
})();

const persist = (token, refresh, user) => {
  if (token) localStorage.setItem('wallet.token', token); else localStorage.removeItem('wallet.token');
  if (refresh) localStorage.setItem('wallet.refresh', refresh); else localStorage.removeItem('wallet.refresh');
  if (user) localStorage.setItem('wallet.user', JSON.stringify(user)); else localStorage.removeItem('wallet.user');
};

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
  initialState: {
    token: storedToken,
    refresh: storedRefresh,
    user: storedUser,
    loading: false,
    error: null,
  },
  reducers: {
    logout(state) {
      state.token = null;
      state.refresh = null;
      state.user = null;
      persist(null, null, null);
    },
    setSession(state, action) {
      const { token, refresh, ...user } = action.payload;
      state.token = token;
      state.refresh = refresh;
      state.user = user;
      persist(token, refresh, user);
    },
  },
  extraReducers: (builder) => {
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
    builder
      .addCase(loginThunk.pending, (s) => { s.loading = true; s.error = null; })
      .addCase(loginThunk.fulfilled, fulfill)
      .addCase(loginThunk.rejected, (s, a) => { s.loading = false; s.error = a.payload; })
      .addCase(registerThunk.pending, (s) => { s.loading = true; s.error = null; })
      .addCase(registerThunk.fulfilled, fulfill)
      .addCase(registerThunk.rejected, (s, a) => { s.loading = false; s.error = a.payload; });
  },
});

export const { logout, setSession } = slice.actions;
export default slice.reducer;

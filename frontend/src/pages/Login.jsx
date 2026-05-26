import { useState } from 'react';
import { useDispatch, useSelector } from 'react-redux';
import { useNavigate } from 'react-router-dom';
import { loginThunk, registerThunk } from '../store/authSlice.js';

const apiBase = import.meta.env.VITE_API_BASE_URL || 'http://localhost:8080';

export default function Login() {
  const [mode, setMode] = useState('login');
  const [email, setEmail] = useState('');
  const [name, setName] = useState('');
  const [password, setPassword] = useState('');
  const auth = useSelector((s) => s.auth);
  const dispatch = useDispatch();
  const navigate = useNavigate();

  const submit = async (e) => {
    e.preventDefault();
    const action = mode === 'login' ? loginThunk({ email, password }) : registerThunk({ email, name, password });
    const r = await dispatch(action);
    if (r.meta.requestStatus === 'fulfilled') navigate('/dashboard');
  };

  return (
    <div className="container" style={{ maxWidth: 420 }}>
      <h1>{mode === 'login' ? 'Sign in' : 'Create account'}</h1>
      <div className="card">
        <form onSubmit={submit}>
          <label className="label">Email</label>
          <input className="input" type="email" value={email} onChange={(e) => setEmail(e.target.value)} required />
          {mode === 'register' && (
            <>
              <label className="label">Name</label>
              <input className="input" value={name} onChange={(e) => setName(e.target.value)} required />
            </>
          )}
          <label className="label">Password</label>
          <input className="input" type="password" value={password} onChange={(e) => setPassword(e.target.value)} required minLength={8} />
          {auth.error && <div className="error">{auth.error}</div>}
          <button className="btn" type="submit" disabled={auth.loading} style={{ width: '100%' }}>
            {auth.loading ? <span className="spinner" /> : (mode === 'login' ? 'Sign in' : 'Create account')}
          </button>
        </form>
        <div style={{ marginTop: 12, textAlign: 'center' }}>
          <a href={`${apiBase}/oauth2/authorization/google`} className="btn secondary" style={{ display: 'block' }}>
            Sign in with Google
          </a>
        </div>
        <div style={{ marginTop: 16, textAlign: 'center' }}>
          <button type="button" className="btn secondary" onClick={() => setMode(mode === 'login' ? 'register' : 'login')}>
            {mode === 'login' ? "Don't have an account? Sign up" : 'Have an account? Sign in'}
          </button>
        </div>
      </div>
    </div>
  );
}

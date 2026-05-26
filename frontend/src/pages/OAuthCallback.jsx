import { useEffect } from 'react';
import { useNavigate, useSearchParams } from 'react-router-dom';
import { useDispatch } from 'react-redux';
import { setSession } from '../store/authSlice.js';
import api from '../services/api.js';

export default function OAuthCallback() {
  const [params] = useSearchParams();
  const dispatch = useDispatch();
  const navigate = useNavigate();

  useEffect(() => {
    const token = params.get('token');
    const refresh = params.get('refresh');
    if (!token) { navigate('/login'); return; }
    (async () => {
      dispatch(setSession({ token, refresh }));
      try {
        const r = await api.get('/api/accounts/me', { headers: { Authorization: `Bearer ${token}` } });
        dispatch(setSession({ token, refresh, userId: r.data.userId, email: '', name: '', role: 'USER' }));
      } catch {}
      navigate('/dashboard');
    })();
  }, [params, dispatch, navigate]);

  return <div className="container"><div className="card">Signing you in <span className="spinner" /></div></div>;
}

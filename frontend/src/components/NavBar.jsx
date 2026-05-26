import { NavLink, useNavigate } from 'react-router-dom';
import { useDispatch, useSelector } from 'react-redux';
import { logout } from '../store/authSlice.js';

export default function NavBar() {
  const auth = useSelector((s) => s.auth);
  const dispatch = useDispatch();
  const navigate = useNavigate();
  if (!auth.token) return null;
  const onLogout = () => { dispatch(logout()); navigate('/login'); };
  const isAdmin = auth.user?.role === 'ADMIN';
  return (
    <div className="nav">
      <div className="brand">Wallet</div>
      <NavLink to="/dashboard">Dashboard</NavLink>
      <NavLink to="/send">Send</NavLink>
      <NavLink to="/history">History</NavLink>
      {isAdmin && <NavLink to="/admin">Admin</NavLink>}
      <div style={{ marginLeft: 'auto' }} className="row">
        <span className="muted">{auth.user?.email}</span>
        <button className="btn secondary" onClick={onLogout}>Logout</button>
      </div>
    </div>
  );
}

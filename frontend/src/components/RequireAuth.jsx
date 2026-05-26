import { useSelector } from 'react-redux';
import { Navigate, useLocation } from 'react-router-dom';

export default function RequireAuth({ children, role }) {
  const auth = useSelector((s) => s.auth);
  const loc = useLocation();
  if (!auth.token) return <Navigate to="/login" state={{ from: loc }} replace />;
  if (role && auth.user?.role !== role) return <Navigate to="/dashboard" replace />;
  return children;
}

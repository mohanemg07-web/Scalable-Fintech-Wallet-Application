import { Routes, Route, Navigate } from 'react-router-dom';
import NavBar from './components/NavBar.jsx';
import RequireAuth from './components/RequireAuth.jsx';
import Login from './pages/Login.jsx';
import Dashboard from './pages/Dashboard.jsx';
import SendMoney from './pages/SendMoney.jsx';
import History from './pages/History.jsx';
import TransactionDetail from './pages/TransactionDetail.jsx';
import Admin from './pages/Admin.jsx';
import OAuthCallback from './pages/OAuthCallback.jsx';

export default function App() {
  return (
    <>
      <NavBar />
      <Routes>
        <Route path="/login" element={<Login />} />
        <Route path="/oauth-callback" element={<OAuthCallback />} />
        <Route path="/dashboard" element={<RequireAuth><Dashboard /></RequireAuth>} />
        <Route path="/send" element={<RequireAuth><SendMoney /></RequireAuth>} />
        <Route path="/history" element={<RequireAuth><History /></RequireAuth>} />
        <Route path="/transactions/:id" element={<RequireAuth><TransactionDetail /></RequireAuth>} />
        <Route path="/admin" element={<RequireAuth role="ADMIN"><Admin /></RequireAuth>} />
        <Route path="*" element={<Navigate to="/dashboard" replace />} />
      </Routes>
    </>
  );
}

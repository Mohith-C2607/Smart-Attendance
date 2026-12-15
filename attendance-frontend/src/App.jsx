import { Navigate, NavLink, Outlet, Route, Routes, useLocation } from 'react-router-dom';
import { useAuth } from './auth.jsx';
import { Loading } from './ui.jsx';
import Login from './pages/Login.jsx';
import Register from './pages/Register.jsx';
import Dashboard from './pages/Dashboard.jsx';
import Classes from './pages/Classes.jsx';
import ClassDetail from './pages/ClassDetail.jsx';
import Students from './pages/Students.jsx';
import EnrollStudent from './pages/EnrollStudent.jsx';
import Session from './pages/Session.jsx';
import Report from './pages/Report.jsx';
import Users from './pages/Users.jsx';
import Account from './pages/Account.jsx';

function Protected({ admin }) {
  const { user, loading } = useAuth();
  const loc = useLocation();
  if (loading) return <Loading />;
  if (!user) return <Navigate to="/login" replace state={{ from: loc.pathname }} />;
  if (admin && user.role !== 'ADMIN') return <Navigate to="/" replace />;
  return <Outlet />;
}

function Layout() {
  const { user, logout, isAdmin } = useAuth();
  return (
    <div className="app">
      <aside className="side">
        <div className="brand"><div className="brand-mark">AR</div><span>Smart Attendance</span></div>
        <nav className="nav" aria-label="Main">
          <NavLink to="/" end>Dashboard</NavLink>
          <NavLink to="/classes">Classes</NavLink>
          <NavLink to="/students" end>Students</NavLink>
          {isAdmin && <NavLink to="/students/enroll">Enroll student</NavLink>}
          {isAdmin && <NavLink to="/users">Users</NavLink>}
          <NavLink to="/account">Account</NavLink>
        </nav>
        <div className="side-foot">
          <div>{user.name}</div>
          <small>{user.role === 'ADMIN' ? 'Administrator' : 'Teacher'}</small>
          <div style={{ marginTop: 8 }}><button className="btn ghost sm" onClick={logout}>Log out</button></div>
        </div>
      </aside>
      <main className="main"><Outlet /></main>
    </div>
  );
}

export default function AppRoutes() {
  return (
    <Routes>
      <Route path="/login" element={<Login />} />
      <Route path="/register" element={<Register />} />
      <Route element={<Protected />}>
        <Route element={<Layout />}>
          <Route index element={<Dashboard />} />
          <Route path="classes" element={<Classes />} />
          <Route path="classes/:id" element={<ClassDetail />} />
          <Route path="classes/:id/report" element={<Report />} />
          <Route path="students" element={<Students />} />
          <Route path="sessions/:id" element={<Session />} />
          <Route path="account" element={<Account />} />
          <Route element={<Protected admin />}>
            <Route path="users" element={<Users />} />
            <Route path="students/enroll" element={<EnrollStudent />} />
          </Route>
        </Route>
      </Route>
      <Route path="*" element={<Navigate to="/" replace />} />
    </Routes>
  );
}

import React from 'react';
import { NavLink, useNavigate } from 'react-router-dom';
import { useAuth } from '../context/AuthContext';

const Navbar = () => {
  const { user, logout, isAdmin } = useAuth();
  const navigate = useNavigate();

  const handleLogout = async () => {
    try {
      await logout();
      navigate('/login');
    } catch (e) {
      // Suppress, navigate anyway
      navigate('/login');
    }
  };

  const navLinkClass = ({ isActive }) =>
    `inline-flex items-center px-1 pt-1 border-b-2 text-sm font-medium h-16 ${
      isActive
        ? 'border-slate-600 text-slate-900 font-semibold'
        : 'border-transparent text-slate-500 hover:border-slate-300 hover:text-slate-700'
    }`;

  return (
    <nav className="border-b border-slate-200 bg-white shadow-sm">
      <div className="mx-auto max-w-7xl px-4 sm:px-6 lg:px-8">
        <div className="flex h-16 justify-between">
          <div className="flex">
            {/* Logo */}
            <div className="flex flex-shrink-0 items-center mr-8">
              <span className="text-xl font-bold tracking-tight text-slate-800">PayLedger</span>
            </div>

            {/* Links */}
            <div className="hidden sm:flex sm:space-x-8">
              <NavLink to="/" className={navLinkClass}>
                Dashboard
              </NavLink>
              <NavLink to="/transfer" className={navLinkClass}>
                Transfer Funds
              </NavLink>
              <NavLink to="/history" className={navLinkClass}>
                History
              </NavLink>

              {/* Admin Links */}
              {isAdmin && (
                <>
                  <div className="h-6 w-px bg-slate-200 self-center mx-2" />
                  <NavLink to="/admin/users" className={navLinkClass}>
                    Admin Users
                  </NavLink>
                  <NavLink to="/admin/transactions" className={navLinkClass}>
                    Admin Tx
                  </NavLink>
                  <NavLink to="/admin/audit-logs" className={navLinkClass}>
                    Admin Audits
                  </NavLink>
                </>
              )}
            </div>
          </div>

          {/* User Section */}
          <div className="flex items-center">
            {user && (
              <div className="flex items-center space-x-4">
                <div className="text-right hidden md:block">
                  <p className="text-xs text-slate-400 font-medium tracking-wide uppercase">{user.role}</p>
                  <p className="text-sm text-slate-600 font-semibold">{user.email}</p>
                </div>
                <button
                  onClick={handleLogout}
                  className="rounded-md bg-white border border-slate-300 px-3 py-1.5 text-sm font-semibold text-slate-700 shadow-sm hover:bg-slate-50 focus:outline-none focus:ring-2 focus:ring-slate-500 focus:ring-offset-2"
                >
                  Logout
                </button>
              </div>
            )}
          </div>
        </div>
      </div>
    </nav>
  );
};

export default Navbar;

import React, { useState, useEffect } from 'react';
import { useAuth } from '../../context/AuthContext';
import * as adminApi from '../../api/admin';
import { formatCurrency } from '../../utils/currency';
import PaginatedTable from '../../components/PaginatedTable';
import StatusBadge from '../../components/StatusBadge';
import ErrorAlert from '../../components/ErrorAlert';

const AdminUsersPage = () => {
  const { user: currentUser } = useAuth();
  const [users, setUsers] = useState([]);
  const [page, setPage] = useState(0);
  const [totalPages, setTotalPages] = useState(0);
  const [loading, setLoading] = useState(false);
  const [updatingWalletId, setUpdatingWalletId] = useState(null);
  const [error, setError] = useState(null);

  const fetchUsers = async () => {
    try {
      setError(null);
      setLoading(true);
      const data = await adminApi.getUsers({ page, size: 10 });
      setUsers(data.content || []);
      setTotalPages(data.totalPages || 0);
    } catch (err) {
      setError(err);
    } finally {
      setLoading(false);
    }
  };

  useEffect(() => {
    fetchUsers();
  }, [page]);

  const handleToggleFreeze = async (userItem) => {
    if (!userItem.walletId) {
      return;
    }
    const newStatus = userItem.walletStatus === 'ACTIVE' ? 'FROZEN' : 'ACTIVE';
    
    setError(null);
    setUpdatingWalletId(userItem.walletId);
    try {
      await adminApi.updateWalletStatus(userItem.walletId, newStatus);
      
      // Update local state to show the modified status instantly
      setUsers((prevUsers) =>
        prevUsers.map((u) =>
          u.walletId === userItem.walletId ? { ...u, walletStatus: newStatus } : u
        )
      );
    } catch (err) {
      setError(err);
    } finally {
      setUpdatingWalletId(null);
    }
  };

  const headers = ['User Email', 'System Role', 'Wallet Status', 'Balance', 'Action'];

  const renderRow = (u) => {
    const isSelf = currentUser?.email === u.email;
    
    return (
      <tr key={u.id} className="hover:bg-slate-50">
        <td className="whitespace-nowrap px-6 py-4 font-semibold text-slate-800">
          {u.email} {isSelf && <span className="text-xs text-slate-400 font-normal">(You)</span>}
        </td>
        <td className="whitespace-nowrap px-6 py-4 text-xs font-semibold uppercase tracking-wider text-slate-500">
          {u.role}
        </td>
        <td className="whitespace-nowrap px-6 py-4">
          {u.walletStatus ? <StatusBadge status={u.walletStatus} /> : <span className="text-slate-400 text-xs italic">No Wallet</span>}
        </td>
        <td className="whitespace-nowrap px-6 py-4 font-bold text-slate-800">
          {u.walletBalance !== null && u.walletBalance !== undefined ? formatCurrency(u.walletBalance) : '-'}
        </td>
        <td className="whitespace-nowrap px-6 py-4">
          {u.walletId ? (
            <button
              onClick={() => handleToggleFreeze(u)}
              disabled={updatingWalletId === u.walletId || isSelf}
              className={`rounded px-3 py-1 text-xs font-bold uppercase tracking-wider shadow-sm disabled:opacity-50 ${
                u.walletStatus === 'ACTIVE'
                  ? 'bg-rose-50 text-rose-700 border border-rose-200 hover:bg-rose-100'
                  : 'bg-emerald-50 text-emerald-700 border border-emerald-200 hover:bg-emerald-100'
              }`}
            >
              {updatingWalletId === u.walletId
                ? 'Processing...'
                : u.walletStatus === 'ACTIVE'
                ? 'Freeze'
                : 'Unfreeze'}
            </button>
          ) : (
            <span className="text-slate-400 text-xs font-medium">-</span>
          )}
        </td>
      </tr>
    );
  };

  return (
    <div className="space-y-6">
      <div className="flex items-center justify-between">
        <h1 className="text-2xl font-bold tracking-tight text-slate-900">Manage Users & Wallets</h1>
      </div>

      {error && <ErrorAlert error={error} />}

      <PaginatedTable
        headers={headers}
        loading={loading}
        data={users}
        renderRow={renderRow}
        page={page}
        totalPages={totalPages}
        onPageChange={setPage}
        emptyMessage="No users registered on the platform."
      />
    </div>
  );
};

export default AdminUsersPage;

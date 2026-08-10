import React, { useState, useEffect } from 'react';
import { Link } from 'react-router-dom';
import { useAuth } from '../context/AuthContext';
import * as walletApi from '../api/wallet';
import * as txApi from '../api/transactions';
import { formatCurrency } from '../utils/currency';
import { formatDate } from '../utils/dateFormatter';
import StatusBadge from '../components/StatusBadge';
import ErrorAlert from '../components/ErrorAlert';

const DashboardPage = () => {
  const { user } = useAuth();
  const [wallet, setWallet] = useState(null);
  const [recentTransactions, setRecentTransactions] = useState([]);
  const [loading, setLoading] = useState(true);
  const [error, setError] = useState(null);

  useEffect(() => {
    const fetchDashboardData = async () => {
      try {
        setError(null);
        setLoading(true);
        
        const walletData = await walletApi.getMyWallet();
        setWallet(walletData);

        const txData = await txApi.getMyTransactions({ page: 0, size: 5 });
        setRecentTransactions(txData.content || []);
      } catch (err) {
        setError(err);
      } finally {
        setLoading(false);
      }
    };

    fetchDashboardData();
  }, []);

  if (loading) {
    return (
      <div className="flex h-64 items-center justify-center">
        <svg className="h-8 w-8 animate-spin text-slate-600" fill="none" viewBox="0 0 24 24">
          <circle className="opacity-25" cx="12" cy="12" r="10" stroke="currentColor" strokeWidth="4"></circle>
          <path className="opacity-75" fill="currentColor" d="M4 12a8 8 0 018-8V0C5.373 0 0 5.373 0 12h4zm2 5.291A7.962 7.962 0 014 12H0c0 3.042 1.135 5.824 3 7.938l3-2.647z"></path>
        </svg>
      </div>
    );
  }

  return (
    <div className="space-y-6">
      <div className="flex items-center justify-between">
        <h1 className="text-2xl font-bold tracking-tight text-slate-900">Dashboard</h1>
      </div>

      {error && <ErrorAlert error={error} />}

      {/* Wallet Card */}
      {wallet && (
        <div className="rounded-lg border border-slate-200 bg-white p-6 shadow-sm">
          <div className="flex items-center justify-between">
            <div>
              <p className="text-xs font-semibold uppercase tracking-wider text-slate-400">Wallet Account Balance</p>
              <h2 className="mt-2 text-4xl font-extrabold text-slate-800 tracking-tight">{formatCurrency(wallet.balance)}</h2>
            </div>
            <div className="text-right">
              <p className="text-xs font-semibold uppercase tracking-wider text-slate-400 mb-1">Status</p>
              <StatusBadge status={wallet.status} />
            </div>
          </div>
          
          <div className="mt-6 flex space-x-3">
            <Link
              to="/transfer"
              className="inline-flex items-center rounded-md bg-slate-600 px-4 py-2 text-sm font-semibold text-white shadow-sm hover:bg-slate-500 focus-visible:outline focus-visible:outline-2 focus-visible:outline-offset-2 focus-visible:outline-slate-600"
            >
              Transfer Funds
            </Link>
          </div>
        </div>
      )}

      {/* Recent Transactions Section */}
      <div className="space-y-3">
        <div className="flex items-center justify-between">
          <h3 className="text-lg font-semibold tracking-tight text-slate-900">Recent Transactions</h3>
          <Link to="/history" className="text-sm font-semibold text-slate-600 hover:text-slate-500">
            View All &rarr;
          </Link>
        </div>

        <div className="overflow-hidden border border-slate-200 bg-white shadow-sm sm:rounded-lg">
          <div className="overflow-x-auto">
            <table className="min-w-full divide-y divide-slate-200 text-left text-sm text-slate-500">
              <thead className="bg-slate-50 text-xs font-semibold uppercase tracking-wider text-slate-700">
                <tr>
                  <th scope="col" className="px-6 py-3">Date</th>
                  <th scope="col" className="px-6 py-3">Counterparty</th>
                  <th scope="col" className="px-6 py-3 text-right">Amount</th>
                  <th scope="col" className="px-6 py-3 text-center">Status</th>
                </tr>
              </thead>
              <tbody className="divide-y divide-slate-200 bg-white">
                {recentTransactions.length === 0 ? (
                  <tr>
                    <td colSpan="4" className="px-6 py-10 text-center text-slate-500 font-medium">
                      No transactions to display.
                    </td>
                  </tr>
                ) : (
                  recentTransactions.map((tx) => {
                    const isDebit = tx.fromUserEmail === user?.email;
                    const counterparty = isDebit ? tx.toUserEmail : tx.fromUserEmail;
                    
                    return (
                      <tr key={tx.id}>
                        <td className="whitespace-nowrap px-6 py-4 font-medium text-slate-700">
                          {formatDate(tx.createdAt)}
                        </td>
                        <td className="whitespace-nowrap px-6 py-4 font-semibold text-slate-800">
                          {counterparty}
                        </td>
                        <td className={`whitespace-nowrap px-6 py-4 text-right font-bold ${isDebit ? 'text-rose-600' : 'text-emerald-600'}`}>
                          {isDebit ? '-' : '+'}{formatCurrency(tx.amount)}
                        </td>
                        <td className="whitespace-nowrap px-6 py-4 text-center">
                          <StatusBadge status={tx.status} />
                        </td>
                      </tr>
                    );
                  })
                )}
              </tbody>
            </table>
          </div>
        </div>
      </div>
    </div>
  );
};

export default DashboardPage;

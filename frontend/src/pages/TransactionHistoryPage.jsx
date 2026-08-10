import React, { useState, useEffect } from 'react';
import { useAuth } from '../context/AuthContext';
import * as txApi from '../api/transactions';
import { formatCurrency } from '../utils/currency';
import { formatDate } from '../utils/dateFormatter';
import FilterBar from '../components/FilterBar';
import PaginatedTable from '../components/PaginatedTable';
import StatusBadge from '../components/StatusBadge';
import ErrorAlert from '../components/ErrorAlert';

const TransactionHistoryPage = () => {
  const { user } = useAuth();
  
  // States for filter and page parameters
  const [transactions, setTransactions] = useState([]);
  const [page, setPage] = useState(0);
  const [totalPages, setTotalPages] = useState(0);
  const [loading, setLoading] = useState(false);
  const [error, setError] = useState(null);

  const [search, setSearch] = useState('');
  const [debouncedSearch, setDebouncedSearch] = useState('');
  const [status, setStatus] = useState('');
  const [fromDate, setFromDate] = useState('');
  const [toDate, setToDate] = useState('');

  // Debounce search value changes by 500ms
  useEffect(() => {
    const handler = setTimeout(() => {
      setDebouncedSearch(search);
      setPage(0);
    }, 500);
    return () => clearTimeout(handler);
  }, [search]);

  // Reset page when other filters change
  useEffect(() => {
    setPage(0);
  }, [status, fromDate, toDate]);

  useEffect(() => {
    const fetchTransactions = async () => {
      try {
        setError(null);
        setLoading(true);

        const params = {
          page,
          size: 10,
          status: status || null,
          from: fromDate ? new Date(fromDate).toISOString() : null,
          to: toDate ? new Date(toDate).toISOString() : null,
          search: debouncedSearch || null,
        };

        const response = await txApi.getMyTransactions(params);
        setTransactions(response.content || []);
        setTotalPages(response.totalPages || 0);
      } catch (err) {
        setError(err);
      } finally {
        setLoading(false);
      }
    };

    fetchTransactions();
  }, [page, status, fromDate, toDate, debouncedSearch]);

  const handleReset = () => {
    setSearch('');
    setStatus('');
    setFromDate('');
    setToDate('');
    setPage(0);
  };

  const headers = ['Date', 'Transaction ID', 'Counterparty', 'Amount', 'Status'];

  const renderRow = (tx) => {
    const isDebit = tx.fromUserEmail === user?.email;
    const counterparty = isDebit ? tx.toUserEmail : tx.fromUserEmail;

    return (
      <tr key={tx.id} className="hover:bg-slate-50">
        <td className="whitespace-nowrap px-6 py-4 font-medium text-slate-700">
          {formatDate(tx.createdAt)}
        </td>
        <td className="whitespace-nowrap px-6 py-4 font-mono text-xs text-slate-400">
          {tx.id}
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
  };

  return (
    <div className="space-y-6">
      <div className="flex items-center justify-between">
        <h1 className="text-2xl font-bold tracking-tight text-slate-900">Transaction History</h1>
      </div>

      {error && <ErrorAlert error={error} />}

      <FilterBar
        searchVal={search}
        onSearchChange={setSearch}
        statusVal={status}
        onStatusChange={setStatus}
        statusOptions={['PENDING', 'SUCCESS', 'FAILED']}
        fromDateVal={fromDate}
        onFromDateChange={setFromDate}
        toDateVal={toDate}
        onToDateChange={setToDate}
        onReset={handleReset}
      />

      <PaginatedTable
        headers={headers}
        loading={loading}
        data={transactions}
        renderRow={renderRow}
        page={page}
        totalPages={totalPages}
        onPageChange={setPage}
        emptyMessage="No matching transaction history found."
      />
    </div>
  );
};

export default TransactionHistoryPage;

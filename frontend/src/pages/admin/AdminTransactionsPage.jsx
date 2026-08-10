import React, { useState, useEffect } from 'react';
import * as adminApi from '../../api/admin';
import { formatCurrency } from '../../utils/currency';
import { formatDate } from '../../utils/dateFormatter';
import FilterBar from '../../components/FilterBar';
import PaginatedTable from '../../components/PaginatedTable';
import StatusBadge from '../../components/StatusBadge';
import ErrorAlert from '../../components/ErrorAlert';

const AdminTransactionsPage = () => {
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

  // Debounce search changes
  useEffect(() => {
    const handler = setTimeout(() => {
      setDebouncedSearch(search);
      setPage(0);
    }, 500);
    return () => clearTimeout(handler);
  }, [search]);

  // Reset page when filters change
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

        const response = await adminApi.getAllTransactions(params);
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

  const headers = ['Date', 'Transaction ID', 'From User', 'To User', 'Amount', 'Status', 'Failure Reason'];

  const renderRow = (tx) => {
    return (
      <tr key={tx.id} className="hover:bg-slate-50">
        <td className="whitespace-nowrap px-6 py-4 font-medium text-slate-700">
          {formatDate(tx.createdAt)}
        </td>
        <td className="whitespace-nowrap px-6 py-4 font-mono text-xs text-slate-400">
          {tx.id}
        </td>
        <td className="whitespace-nowrap px-6 py-4 font-semibold text-slate-800">
          {tx.fromUserEmail}
        </td>
        <td className="whitespace-nowrap px-6 py-4 font-semibold text-slate-800">
          {tx.toUserEmail}
        </td>
        <td className="whitespace-nowrap px-6 py-4 font-bold text-slate-800 text-right">
          {formatCurrency(tx.amount)}
        </td>
        <td className="whitespace-nowrap px-6 py-4 text-center">
          <StatusBadge status={tx.status} />
        </td>
        <td className="px-6 py-4 text-xs font-medium text-rose-600 max-w-xs truncate" title={tx.failureReason}>
          {tx.failureReason || '-'}
        </td>
      </tr>
    );
  };

  return (
    <div className="space-y-6">
      <div className="flex items-center justify-between">
        <h1 className="text-2xl font-bold tracking-tight text-slate-900">All Transactions</h1>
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
        emptyMessage="No system transactions found."
      />
    </div>
  );
};

export default AdminTransactionsPage;

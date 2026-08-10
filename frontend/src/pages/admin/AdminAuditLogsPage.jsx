import React, { useState, useEffect } from 'react';
import * as adminApi from '../../api/admin';
import { formatDate } from '../../utils/dateFormatter';
import FilterBar from '../../components/FilterBar';
import PaginatedTable from '../../components/PaginatedTable';
import ErrorAlert from '../../components/ErrorAlert';

const AdminAuditLogsPage = () => {
  const [logs, setLogs] = useState([]);
  const [page, setPage] = useState(0);
  const [totalPages, setTotalPages] = useState(0);
  const [loading, setLoading] = useState(false);
  const [error, setError] = useState(null);

  const [search, setSearch] = useState('');
  const [debouncedSearch, setDebouncedSearch] = useState('');
  
  // Debounce search changes
  useEffect(() => {
    const handler = setTimeout(() => {
      setDebouncedSearch(search);
      setPage(0);
    }, 500);
    return () => clearTimeout(handler);
  }, [search]);

  useEffect(() => {
    const fetchAuditLogs = async () => {
      try {
        setError(null);
        setLoading(true);

        const params = {
          page,
          size: 15,
          search: debouncedSearch || null,
        };

        const response = await adminApi.getAuditLogs(params);
        setLogs(response.content || []);
        setTotalPages(response.totalPages || 0);
      } catch (err) {
        setError(err);
      } finally {
        setLoading(false);
      }
    };

    fetchAuditLogs();
  }, [page, debouncedSearch]);

  const handleReset = () => {
    setSearch('');
    setPage(0);
  };

  const headers = ['Timestamp', 'Log ID', 'Actor Email', 'Action', 'Action Details'];

  const renderRow = (log) => {
    return (
      <tr key={log.id} className="hover:bg-slate-50">
        <td className="whitespace-nowrap px-6 py-4 font-medium text-slate-700">
          {formatDate(log.createdAt)}
        </td>
        <td className="whitespace-nowrap px-6 py-4 font-mono text-xs text-slate-400">
          {log.id}
        </td>
        <td className="whitespace-nowrap px-6 py-4 font-semibold text-slate-800">
          {log.userEmail || <span className="text-slate-400 italic">SYSTEM</span>}
        </td>
        <td className="whitespace-nowrap px-6 py-4">
          <span className="inline-flex items-center rounded-md bg-slate-100 px-2 py-0.5 text-xs font-semibold text-slate-800 uppercase tracking-wider">
            {log.action}
          </span>
        </td>
        <td className="px-6 py-4 text-xs font-medium text-slate-600 max-w-md break-words">
          {log.details}
        </td>
      </tr>
    );
  };

  return (
    <div className="space-y-6">
      <div className="flex items-center justify-between">
        <h1 className="text-2xl font-bold tracking-tight text-slate-900">System Audit Logs</h1>
      </div>

      {error && <ErrorAlert error={error} />}

      <FilterBar
        searchVal={search}
        onSearchChange={setSearch}
        onReset={handleReset}
      />

      <PaginatedTable
        headers={headers}
        loading={loading}
        data={logs}
        renderRow={renderRow}
        page={page}
        totalPages={totalPages}
        onPageChange={setPage}
        emptyMessage="No system audit logs found."
      />
    </div>
  );
};

export default AdminAuditLogsPage;

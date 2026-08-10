import React from 'react';

const FilterBar = ({
  searchVal,
  onSearchChange,
  statusVal,
  onStatusChange,
  statusOptions = [],
  fromDateVal,
  onFromDateChange,
  toDateVal,
  onToDateChange,
  onReset,
}) => {
  return (
    <div className="rounded-lg border border-slate-200 bg-white p-4 shadow-sm">
      <div className="grid grid-cols-1 gap-4 sm:grid-cols-2 lg:grid-cols-5">
        {/* Search */}
        {onSearchChange && (
          <div className="flex flex-col">
            <label htmlFor="search" className="text-xs font-semibold text-slate-500 uppercase tracking-wider mb-1">Search</label>
            <input
              type="text"
              id="search"
              placeholder="Email or Transaction ID..."
              value={searchVal || ''}
              onChange={(e) => onSearchChange(e.target.value)}
              className="rounded-md border border-slate-300 px-3 py-1.5 text-sm shadow-sm focus:border-slate-500 focus:outline-none focus:ring-1 focus:ring-slate-500"
            />
          </div>
        )}

        {/* Status Dropdown */}
        {onStatusChange && (
          <div className="flex flex-col">
            <label htmlFor="status" className="text-xs font-semibold text-slate-500 uppercase tracking-wider mb-1">Status</label>
            <select
              id="status"
              value={statusVal || ''}
              onChange={(e) => onStatusChange(e.target.value)}
              className="rounded-md border border-slate-300 px-3 py-1.5 text-sm shadow-sm focus:border-slate-500 focus:outline-none focus:ring-1 focus:ring-slate-500"
            >
              <option value="">All Statuses</option>
              {statusOptions.map((opt, index) => (
                <option key={index} value={opt}>
                  {opt}
                </option>
              ))}
            </select>
          </div>
        )}

        {/* From Date */}
        {onFromDateChange && (
          <div className="flex flex-col">
            <label htmlFor="from" className="text-xs font-semibold text-slate-500 uppercase tracking-wider mb-1">Start Date</label>
            <input
              type="datetime-local"
              id="from"
              value={fromDateVal || ''}
              onChange={(e) => onFromDateChange(e.target.value)}
              className="rounded-md border border-slate-300 px-3 py-1.5 text-sm shadow-sm focus:border-slate-500 focus:outline-none focus:ring-1 focus:ring-slate-500"
            />
          </div>
        )}

        {/* To Date */}
        {onToDateChange && (
          <div className="flex flex-col">
            <label htmlFor="to" className="text-xs font-semibold text-slate-500 uppercase tracking-wider mb-1">End Date</label>
            <input
              type="datetime-local"
              id="to"
              value={toDateVal || ''}
              onChange={(e) => onToDateChange(e.target.value)}
              className="rounded-md border border-slate-300 px-3 py-1.5 text-sm shadow-sm focus:border-slate-500 focus:outline-none focus:ring-1 focus:ring-slate-500"
            />
          </div>
        )}

        {/* Action Button */}
        {onReset && (
          <div className="flex items-end">
            <button
              type="button"
              onClick={onReset}
              className="w-full rounded-md border border-slate-300 bg-white px-4 py-2 text-sm font-semibold text-slate-700 shadow-sm hover:bg-slate-50 focus:outline-none focus:ring-2 focus:ring-slate-500 focus:ring-offset-2"
            >
              Reset Filters
            </button>
          </div>
        )}
      </div>
    </div>
  );
};

export default FilterBar;

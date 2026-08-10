import React from 'react';

const StatusBadge = ({ status }) => {
  const normalizedStatus = (status || '').toUpperCase();

  let colors = 'bg-slate-100 text-slate-800'; // Default fallback

  if (normalizedStatus === 'SUCCESS' || normalizedStatus === 'ACTIVE') {
    colors = 'bg-emerald-50 text-emerald-700 border-emerald-200';
  } else if (normalizedStatus === 'PENDING') {
    colors = 'bg-amber-50 text-amber-700 border-amber-200';
  } else if (normalizedStatus === 'FAILED' || normalizedStatus === 'FROZEN') {
    colors = 'bg-rose-50 text-rose-700 border-rose-200';
  }

  return (
    <span className={`inline-flex items-center rounded-md border px-2.5 py-0.5 text-xs font-semibold uppercase tracking-wider ${colors}`}>
      {status}
    </span>
  );
};

export default StatusBadge;

import axiosClient from './axiosClient';

export const getUsers = async (params) => {
  const response = await axiosClient.get('/admin/users', { params });
  return response.data;
};

export const getAllTransactions = async (params) => {
  const response = await axiosClient.get('/admin/transactions', { params });
  return response.data;
};

export const getAuditLogs = async (params) => {
  const response = await axiosClient.get('/admin/audit-logs', { params });
  return response.data;
};

export const updateWalletStatus = async (walletId, status) => {
  const response = await axiosClient.patch(`/admin/wallets/${walletId}/status`, { status });
  return response.data;
};

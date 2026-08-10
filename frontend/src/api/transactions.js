import axiosClient from './axiosClient';

export const transfer = async (idempotencyKey, { toWalletId, toEmail, amount }) => {
  const response = await axiosClient.post(
    '/transactions/transfer',
    { toWalletId, toEmail, amount },
    {
      headers: {
        'Idempotency-Key': idempotencyKey,
      },
    }
  );
  return response.data;
};

export const getMyTransactions = async (params) => {
  const response = await axiosClient.get('/transactions', { params });
  return response.data;
};

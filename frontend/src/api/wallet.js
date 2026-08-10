import axiosClient from './axiosClient';

export const getMyWallet = async () => {
  const response = await axiosClient.get('/wallet/me');
  return response.data;
};

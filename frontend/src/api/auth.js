import axiosClient from './axiosClient';

export const register = async (email, password) => {
  return axiosClient.post('/auth/register', { email, password });
};

export const login = async (email, password) => {
  const response = await axiosClient.post('/auth/login', { email, password });
  return response.data;
};

export const refresh = async (refreshToken) => {
  const response = await axiosClient.post('/auth/refresh', { refreshToken });
  return response.data;
};

export const logout = async (refreshToken) => {
  return axiosClient.post('/auth/logout', { refreshToken });
};

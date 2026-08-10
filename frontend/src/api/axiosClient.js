import axios from 'axios';

const axiosClient = axios.create({
  baseURL: '/api',
  headers: {
    'Content-Type': 'application/json',
  },
});

// A second client specifically for silent refresh requests to avoid interceptor recursion
const refreshClient = axios.create({
  baseURL: '/api',
  headers: {
    'Content-Type': 'application/json',
  },
});

let accessToken = null;
let logoutCallback = null;

export const setLocalAccessToken = (token) => {
  accessToken = token;
};

export const setLogoutCallback = (cb) => {
  logoutCallback = cb;
};

// Request Interceptor
axiosClient.interceptors.request.use(
  (config) => {
    if (accessToken) {
      config.headers['Authorization'] = `Bearer ${accessToken}`;
    }
    return config;
  },
  (error) => Promise.reject(error)
);

// Response Interceptor variables
let isRefreshing = false;
let failedQueue = [];

const processQueue = (error, token = null) => {
  failedQueue.forEach((prom) => {
    if (error) {
      prom.reject(error);
    } else {
      prom.resolve(token);
    }
  });
  failedQueue = [];
};

// Response Interceptor
axiosClient.interceptors.response.use(
  (response) => response,
  async (error) => {
    const originalRequest = error.config;

    // Check if unauthorized and not already retried
    if (error.response && error.response.status === 401 && !originalRequest._retry) {
      
      // If it's a login request that failed, do not attempt to refresh
      if (originalRequest.url.includes('/auth/login')) {
        return Promise.reject(error);
      }

      originalRequest._retry = true;

      if (isRefreshing) {
        return new Promise((resolve, reject) => {
          failedQueue.push({
            resolve: (token) => {
              originalRequest.headers['Authorization'] = `Bearer ${token}`;
              resolve(axiosClient(originalRequest));
            },
            reject: (err) => {
              reject(err);
            },
          });
        });
      }

      isRefreshing = true;

      const rawRefreshToken = localStorage.getItem('refreshToken');
      if (!rawRefreshToken) {
        isRefreshing = false;
        if (logoutCallback) {
          logoutCallback();
        }
        return Promise.reject(error);
      }

      try {
        /*
          Production systems should use HttpOnly Secure Cookies.
          localStorage is used here only because this is a frontend-only portfolio project.
        */
        const response = await refreshClient.post('/auth/refresh', {
          refreshToken: rawRefreshToken,
        });

        const newAccessToken = response.data.accessToken;
        const newRefreshToken = response.data.refreshToken;

        // Store long-lived refresh token in localStorage
        localStorage.setItem('refreshToken', newRefreshToken);
        setLocalAccessToken(newAccessToken);

        processQueue(null, newAccessToken);
        isRefreshing = false;

        originalRequest.headers['Authorization'] = `Bearer ${newAccessToken}`;
        return axiosClient(originalRequest);
      } catch (refreshError) {
        processQueue(refreshError, null);
        isRefreshing = false;

        if (logoutCallback) {
          logoutCallback();
        }
        return Promise.reject(error);
      }
    }

    return Promise.reject(error);
  }
);

export default axiosClient;

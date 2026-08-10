import React, { createContext, useState, useEffect, useContext, useCallback } from 'react';
import { jwtDecode } from 'jwt-decode';
import * as authApi from '../api/auth';
import { setLocalAccessToken, setLogoutCallback } from '../api/axiosClient';

const AuthContext = createContext(null);

const decodeUser = (token) => {
  try {
    const payload = jwtDecode(token);
    return {
      id: payload.sub,
      email: payload.email,
      role: payload.role, // USER or ADMIN
    };
  } catch (e) {
    return null;
  }
};

export const AuthProvider = ({ children }) => {
  const [accessToken, setAccessTokenState] = useState(null);
  const [user, setUser] = useState(null);
  const [loading, setLoading] = useState(true);

  // Sync token state to client variable and state memory
  const updateAccessToken = useCallback((token) => {
    setAccessTokenState(token);
    setLocalAccessToken(token);
    if (token) {
      setUser(decodeUser(token));
    } else {
      setUser(null);
    }
  }, []);

  const forceLogout = useCallback(() => {
    localStorage.removeItem('refreshToken');
    updateAccessToken(null);
    setLoading(false);
  }, [updateAccessToken]);

  const login = async (email, password) => {
    const data = await authApi.login(email, password);
    /*
      Production systems should use HttpOnly Secure Cookies.
      localStorage is used here only because this is a frontend-only portfolio project.
    */
    localStorage.setItem('refreshToken', data.refreshToken);
    updateAccessToken(data.accessToken);
    return decodeUser(data.accessToken);
  };

  const logout = async () => {
    const rawRefreshToken = localStorage.getItem('refreshToken');
    if (rawRefreshToken) {
      try {
        await authApi.logout(rawRefreshToken);
      } catch (e) {
        // Suppress failure, proceed with local cleanup
      }
    }
    forceLogout();
  };

  // Perform silent refresh on app mount
  useEffect(() => {
    const performSilentRefresh = async () => {
      const rawRefreshToken = localStorage.getItem('refreshToken');
      if (!rawRefreshToken) {
        setLoading(false);
        return;
      }

      try {
        const data = await authApi.refresh(rawRefreshToken);
        localStorage.setItem('refreshToken', data.refreshToken);
        updateAccessToken(data.accessToken);
      } catch (e) {
        // Invalid/expired token -> clear credentials
        localStorage.removeItem('refreshToken');
      } finally {
        setLoading(false);
      }
    };

    // Register Axios 401 callback for automatic logging out
    setLogoutCallback(forceLogout);

    performSilentRefresh();
  }, [updateAccessToken, forceLogout]);

  const value = {
    accessToken,
    user,
    loading,
    isAuthenticated: !!accessToken,
    isAdmin: user?.role === 'ADMIN',
    login,
    logout,
  };

  return <AuthContext.Provider value={value}>{children}</AuthContext.Provider>;
};

export const useAuth = () => {
  const context = useContext(AuthContext);
  if (!context) {
    throw new Error('useAuth must be used within an AuthProvider');
  }
  return context;
};

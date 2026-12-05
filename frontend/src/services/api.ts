import axios from 'axios';
import type { InternalAxiosRequestConfig } from 'axios';
import { InteractionRequiredAuthError } from '@azure/msal-browser';
import { msalInstance, tokenRequest } from '../auth/msalConfig';
import { ENV } from '../config/env.config';

export const api = axios.create({
  baseURL: ENV.API_GATEWAY_URL,
  headers: {
    'Content-Type': 'application/json',
  },
  timeout: 15000,
});

api.interceptors.request.use(
  async (config: InternalAxiosRequestConfig) => {
    try {
      const accounts = msalInstance.getAllAccounts();
      if (accounts.length > 0) {
        let activeAccount = msalInstance.getActiveAccount();
        if (!activeAccount) {
          activeAccount = accounts[0];
          msalInstance.setActiveAccount(activeAccount);
        }

        const response = await msalInstance.acquireTokenSilent({
          ...tokenRequest,
          account: activeAccount,
        });

        if (response?.accessToken) {
          config.headers.Authorization = `Bearer ${response.accessToken}`;
        }
      }
    } catch (error) {
      console.warn('[Axios Interceptor] Falló acquireTokenSilent:', error);
      if (error instanceof InteractionRequiredAuthError) {
        await msalInstance.acquireTokenRedirect(tokenRequest);
      }
    }
    return config;
  },
  (error) => Promise.reject(error)
);

api.interceptors.response.use(
  (response) => response,
  async (error) => {
    const originalConfig = error.config as (InternalAxiosRequestConfig & { _retried?: boolean }) | undefined;
    if (error.response?.status === 401 && originalConfig && !originalConfig._retried) {
      originalConfig._retried = true;
      try {
        const account = msalInstance.getActiveAccount() || msalInstance.getAllAccounts()[0];
        if (account) {
          const refreshed = await msalInstance.acquireTokenSilent({
            ...tokenRequest,
            account,
            forceRefresh: true,
          });
          if (refreshed?.accessToken) {
            originalConfig.headers.Authorization = `Bearer ${refreshed.accessToken}`;
            return api(originalConfig);
          }
        }
      } catch {
        console.warn('[BFF API] 401 Unauthorized - No fue posible renovar el token silenciosamente.');
      }
    } else if (error.response?.status === 403) {
      console.warn('[BFF API] 403 Forbidden - Acceso denegado.');
    }
    return Promise.reject(error);
  }
);

export default api;

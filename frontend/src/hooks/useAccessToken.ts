import { useAuth } from './useAuth';
import { decodeJwt } from '../utils/jwt';

export const useAccessToken = () => {
  const { accessToken, acquireToken } = useAuth();

  const getValidToken = async (): Promise<string | null> => {
    if (accessToken) {
      const claims = decodeJwt(accessToken);
      const nowSec = Math.floor(Date.now() / 1000);
      if (claims?.exp && claims.exp > nowSec + 30) {
        return accessToken;
      }
    }
    return await acquireToken();
  };

  return {
    accessToken,
    getValidToken,
  };
};

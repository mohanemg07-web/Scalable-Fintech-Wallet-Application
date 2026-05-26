import axios from 'axios';
import Constants from 'expo-constants';

// Same auth-bridge pattern as the web app — keeps this module independent of the
// store and avoids the circular-import / TDZ trap.
let tokenProvider = async () => null;
let onUnauthorized = () => {};

export function setAuthBridge(getToken, handleUnauthorized) {
  if (typeof getToken === 'function') tokenProvider = getToken;
  if (typeof handleUnauthorized === 'function') onUnauthorized = handleUnauthorized;
}

const baseURL =
  Constants.expoConfig?.extra?.apiBaseUrl ||
  Constants.manifest?.extra?.apiBaseUrl ||
  'http://localhost:8080';

export const api = axios.create({ baseURL });

api.interceptors.request.use(async (config) => {
  const token = await tokenProvider();
  if (token) config.headers.Authorization = `Bearer ${token}`;
  return config;
});

api.interceptors.response.use(
  (r) => r,
  (e) => {
    if (e.response && e.response.status === 401) onUnauthorized();
    return Promise.reject(e);
  }
);

export default api;

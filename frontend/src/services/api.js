import axios from 'axios';

// Auth bridge wired from main.jsx after the Redux store is constructed.
// Keeping this module independent of the store breaks the import cycle
//   store/index.js -> slices -> services/api.js -> store/index.js
// which previously left reducer bindings in TDZ at configureStore time.
let tokenProvider = () => null;
let onUnauthorized = () => {};

export function setAuthBridge(getToken, handleUnauthorized) {
  if (typeof getToken === 'function') tokenProvider = getToken;
  if (typeof handleUnauthorized === 'function') onUnauthorized = handleUnauthorized;
}

const baseURL = import.meta.env.VITE_API_BASE_URL || 'http://localhost:8080';

export const api = axios.create({ baseURL });

api.interceptors.request.use((config) => {
  const token = tokenProvider();
  if (token) {
    config.headers.Authorization = `Bearer ${token}`;
  }
  return config;
});

api.interceptors.response.use(
  (response) => response,
  (error) => {
    if (error.response && error.response.status === 401) {
      onUnauthorized();
    }
    return Promise.reject(error);
  }
);

export default api;

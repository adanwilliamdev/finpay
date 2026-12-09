import axios from 'axios';

const API_URL = process.env.REACT_APP_API_URL || 'http://localhost:8080/api';

const api = axios.create({
  baseURL: API_URL,
  timeout: 30000,
  headers: {
    'Content-Type': 'application/json',
  },
});

// Request interceptor to add token
api.interceptors.request.use(
  (config) => {
    const token = localStorage.getItem(process.env.REACT_APP_TOKEN_KEY);
    if (token) {
      config.headers.Authorization = `Bearer ${token}`;
    }
    return config;
  },
  (error) => {
    return Promise.reject(error);
  }
);

// A wrong password on login/register is also a 401, but it is not an expired session:
// keep the page (and the form's error message) instead of reloading it.
const isAuthFormRequest = (url = '') => url.includes('/auth/login') || url.includes('/auth/register');

// Response interceptor to handle expired sessions. Components show their own error messages
// (including 429 "Too many attempts" from the rate limiter), so no toasts here.
api.interceptors.response.use(
  (response) => response,
  (error) => {
    if (error.response?.status === 401 && !isAuthFormRequest(error.config?.url)) {
      localStorage.removeItem(process.env.REACT_APP_TOKEN_KEY);
      if (window.location.pathname !== '/login') {
        window.location.href = '/login';
      }
    }
    return Promise.reject(error);
  }
);

export default api;

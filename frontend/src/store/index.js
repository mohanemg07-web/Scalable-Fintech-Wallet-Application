import { configureStore } from '@reduxjs/toolkit';
import authReducer from './authSlice.js';
import accountReducer from './accountSlice.js';
import transactionReducer from './transactionSlice.js';

export const store = configureStore({
  reducer: {
    auth: authReducer,
    account: accountReducer,
    transactions: transactionReducer,
  },
});

import React from 'react';
import ReactDOM from 'react-dom/client';
import { Provider } from 'react-redux';
import { BrowserRouter } from 'react-router-dom';
import App from './App.jsx';
import { store } from './store/index.js';
import { logout } from './store/authSlice.js';
import { setAuthBridge } from './services/api.js';
import './styles.css';

setAuthBridge(
  () => store.getState().auth.token,
  () => store.dispatch(logout())
);

ReactDOM.createRoot(document.getElementById('root')).render(
  <React.StrictMode>
    <Provider store={store}>
      <BrowserRouter>
        <App />
      </BrowserRouter>
    </Provider>
  </React.StrictMode>
);

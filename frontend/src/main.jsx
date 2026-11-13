import React from 'react';
import ReactDOM from 'react-dom/client';
import { BrowserRouter } from 'react-router-dom';
import { GoogleOAuthProvider } from '@react-oauth/google';
import { AuthProvider } from './auth/AuthContext.jsx';
import App from './App.jsx';
import { restoreSpaPath } from './spaFallback.js';
import ErrorBoundary from './components/ui/ErrorBoundary.jsx';
import ConnectionStatus from './components/pwa/ConnectionStatus.jsx';
import PwaUpdatePrompt from './components/pwa/PwaUpdatePrompt.jsx';
import './styles/index.css';
import './styles/account.css';
import './styles/auth.css';

restoreSpaPath();

ReactDOM.createRoot(document.getElementById('root')).render(
  <React.StrictMode>
    <GoogleOAuthProvider clientId={import.meta.env.VITE_GOOGLE_CLIENT_ID}>
      <AuthProvider>
        <BrowserRouter>
          <ConnectionStatus />
          <ErrorBoundary>
            <App />
          </ErrorBoundary>
          <PwaUpdatePrompt />
        </BrowserRouter>
      </AuthProvider>
    </GoogleOAuthProvider>
  </React.StrictMode>
);

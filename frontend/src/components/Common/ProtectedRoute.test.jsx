import React from 'react';
import { render, screen } from '@testing-library/react';
import { MemoryRouter, Route, Routes } from 'react-router-dom';
import { AuthContext } from '../../context/AuthContext';
import ProtectedRoute from './ProtectedRoute';

const renderAt = (auth, { requiredRole } = {}) =>
  render(
    <AuthContext.Provider value={auth}>
      <MemoryRouter initialEntries={['/secret']}>
        <Routes>
          <Route path="/login" element={<p>login page</p>} />
          <Route path="/" element={<p>home page</p>} />
          <Route
            path="/secret"
            element={
              <ProtectedRoute requiredRole={requiredRole}>
                <p>secret content</p>
              </ProtectedRoute>
            }
          />
        </Routes>
      </MemoryRouter>
    </AuthContext.Provider>
  );

const signedIn = (role) => ({ isAuthenticated: true, loading: false, user: { role } });

describe('ProtectedRoute', () => {
  it('shows a spinner, and no content, while the session is being restored', () => {
    renderAt({ isAuthenticated: false, loading: true, user: null });

    expect(screen.getByRole('progressbar')).toBeInTheDocument();
    expect(screen.queryByText('secret content')).not.toBeInTheDocument();
    expect(screen.queryByText('login page')).not.toBeInTheDocument();
  });

  it('sends anonymous visitors to /login', () => {
    renderAt({ isAuthenticated: false, loading: false, user: null });

    expect(screen.getByText('login page')).toBeInTheDocument();
    expect(screen.queryByText('secret content')).not.toBeInTheDocument();
  });

  it('renders the page for a signed-in user', () => {
    renderAt(signedIn('USER'));

    expect(screen.getByText('secret content')).toBeInTheDocument();
  });

  it('sends a user without the required role home, but lets an admin through', () => {
    const { unmount } = renderAt(signedIn('USER'), { requiredRole: 'AUDITOR' });
    expect(screen.getByText('home page')).toBeInTheDocument();
    unmount();

    renderAt(signedIn('ADMIN'), { requiredRole: 'AUDITOR' });
    expect(screen.getByText('secret content')).toBeInTheDocument();
  });
});

import React from 'react';
import { render, screen, waitFor } from '@testing-library/react';
import userEvent from '@testing-library/user-event';
import { MemoryRouter } from 'react-router-dom';
import { AuthContext } from '../../context/AuthContext';
import Login from './Login';

const mockNavigate = vi.fn();
vi.mock('react-router-dom', async () => ({
  ...(await vi.importActual('react-router-dom')),
  useNavigate: () => mockNavigate,
}));
vi.mock('react-toastify', () => ({ toast: { success: vi.fn(), error: vi.fn() } }));

const renderLogin = (login) =>
  render(
    <AuthContext.Provider value={{ login }}>
      <MemoryRouter>
        <Login />
      </MemoryRouter>
    </AuthContext.Provider>
  );

describe('Login', () => {
  beforeEach(() => mockNavigate.mockClear());

  it('validates required fields before calling the API', async () => {
    const login = vi.fn();
    renderLogin(login);

    await userEvent.click(screen.getByRole('button', { name: /entrar/i }));

    expect(await screen.findByText('O e-mail é obrigatório')).toBeInTheDocument();
    expect(screen.getByText('A senha é obrigatória')).toBeInTheDocument();
    expect(login).not.toHaveBeenCalled();
  });

  it('logs in and goes to the dashboard', async () => {
    const login = vi.fn().mockResolvedValue({});
    renderLogin(login);

    await userEvent.type(screen.getByLabelText(/e-mail/i), 'ana@example.com');
    await userEvent.type(screen.getByLabelText(/^senha/i), 'Secret@123');
    await userEvent.click(screen.getByRole('button', { name: /entrar/i }));

    await waitFor(() => expect(login).toHaveBeenCalledWith('ana@example.com', 'Secret@123'));
    expect(mockNavigate).toHaveBeenCalledWith('/');
  });

  it("shows the server's message when the credentials are wrong", async () => {
    const login = vi.fn().mockRejectedValue({ response: { data: { message: 'Invalid credentials' } } });
    renderLogin(login);

    await userEvent.type(screen.getByLabelText(/e-mail/i), 'ana@example.com');
    await userEvent.type(screen.getByLabelText(/^senha/i), 'wrong');
    await userEvent.click(screen.getByRole('button', { name: /entrar/i }));

    expect(await screen.findByText('Invalid credentials')).toBeInTheDocument();
    expect(mockNavigate).not.toHaveBeenCalled();
  });
});

import { expect, test, type Page } from '@playwright/test';

// The seeded demo user (SEED_DEMO_USERS=true) has R$ 1.000,00. Its password is whatever the stack
// was started with (SEED_USER_PASSWORD); there is no default outside the dev profile.
const SENDER_EMAIL = process.env.E2E_USER_EMAIL || 'user@finpay.com';
const SENDER_PASSWORD = process.env.E2E_USER_PASSWORD;

// A throwaway recipient is registered through the UI on every run, so the test never depends on
// (or pollutes) shared state and is repeatable against the same database.
const unique = Date.now().toString(36);
const RECIPIENT_EMAIL = `e2e-${unique}@example.com`;
const RECIPIENT_PASSWORD = 'E2e@Passw0rd!';
const DESCRIPTION = `e2e-${unique}`;

const signIn = async (page: Page, email: string, password: string) => {
  await page.goto('/login');
  await page.getByLabel('E-mail').fill(email);
  await page.getByLabel('Senha', { exact: true }).fill(password);
  await page.getByRole('button', { name: 'Entrar' }).click();
  await expect(page.getByRole('heading', { name: /^Olá, / })).toBeVisible();
};

const signOut = async (page: Page) => {
  await page.getByRole('button', { name: 'Menu da conta' }).click();
  await page.getByRole('menuitem', { name: 'Sair' }).click();
  await expect(page).toHaveURL(/\/login$/);
};

test.skip(!SENDER_PASSWORD, 'E2E_USER_PASSWORD is not set (password of the seeded demo user)');

test('login -> transfer -> reversal request -> approval, through cookies, CSRF and the real API', async ({ page }) => {
  // 1. Recipient registers (also proves register sets the session cookies) and reads the wallet number.
  await page.goto('/register');
  await page.getByLabel('Nome completo').fill('Destinatário E2E');
  await page.getByLabel('E-mail').fill(RECIPIENT_EMAIL);
  await page.getByLabel('Senha', { exact: true }).fill(RECIPIENT_PASSWORD);
  await page.getByLabel('Confirmar senha').fill(RECIPIENT_PASSWORD);
  await page.getByRole('button', { name: 'Criar conta' }).click();
  await expect(page.getByRole('heading', { name: /^Olá, / })).toBeVisible();

  await page.getByRole('link', { name: 'Carteira', exact: true }).click();
  const walletNumber = (
    await page.getByText('Número da carteira').locator('xpath=following-sibling::*[1]').innerText()
  ).trim();
  expect(walletNumber).not.toBe('');
  await signOut(page);

  // 2. Sender logs in and transfers R$ 10,50 to the recipient.
  await signIn(page, SENDER_EMAIL, SENDER_PASSWORD!);
  await page.getByRole('link', { name: 'Nova transferência', exact: true }).click();
  await page.getByLabel('Número da carteira de destino').fill(walletNumber);
  await page.getByLabel('Valor (R$)').fill('10,50');
  await page.getByLabel('Descrição (opcional)').fill(DESCRIPTION);
  await page.getByRole('button', { name: 'Continuar' }).click();
  await page.getByRole('button', { name: 'Confirmar transferência' }).click();
  await expect(page.getByText('Transferência concluída!')).toBeVisible();

  // 3. The sender asks for the money back.
  await page.getByRole('link', { name: 'Transações', exact: true }).click();
  const row = page.getByRole('row').filter({ hasText: DESCRIPTION });
  await expect(row).toBeVisible();
  await expect(row).toContainText('10,50');
  await expect(row).toContainText('Concluída');

  page.once('dialog', (dialog) => void dialog.accept()); // window.confirm
  await row.getByRole('button', { name: 'Pedir estorno' }).click();
  await expect(row).toContainText('Estorno solicitado');
  await signOut(page);

  // 4. The recipient approves it.
  await signIn(page, RECIPIENT_EMAIL, RECIPIENT_PASSWORD);
  await page.getByRole('link', { name: 'Transações', exact: true }).click();
  const incoming = page.getByRole('row').filter({ hasText: DESCRIPTION }).filter({ hasText: 'Transferência' });
  page.once('dialog', (dialog) => void dialog.accept());
  await incoming.getByRole('button', { name: 'Aprovar estorno' }).click();
  await expect(incoming).toContainText('Revertida');
});

test('a session survives a full page reload (cookie-based, nothing in storage)', async ({ page }) => {
  await signIn(page, SENDER_EMAIL, SENDER_PASSWORD!);

  await page.reload();

  await expect(page.getByRole('heading', { name: /^Olá, / })).toBeVisible();
  expect(await page.evaluate(() => window.localStorage.length)).toBe(0);
});

test('protected pages send anonymous visitors to the login', async ({ page }) => {
  await page.goto('/transfer');

  await expect(page).toHaveURL(/\/login$/);
});

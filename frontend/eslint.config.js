import js from '@eslint/js';
import globals from 'globals';
import reactHooks from 'eslint-plugin-react-hooks';
import reactRefresh from 'eslint-plugin-react-refresh';
import tseslint from 'typescript-eslint';

// CI runs `eslint --max-warnings 0`: a warning is a failure, so rules are either errors or off.
export default tseslint.config(
  { ignores: ['dist', 'build', 'coverage', 'playwright-report', 'test-results'] },
  {
    files: ['**/*.{js,jsx,ts,tsx}'],
    extends: [js.configs.recommended, ...tseslint.configs.recommended],
    languageOptions: {
      ecmaVersion: 2022,
      globals: { ...globals.browser, ...globals.node },
      parserOptions: { ecmaFeatures: { jsx: true } },
    },
    plugins: { 'react-hooks': reactHooks, 'react-refresh': reactRefresh },
    rules: {
      ...reactHooks.configs.recommended.rules,
      'react-refresh/only-export-components': ['warn', { allowConstantExport: true }],
      '@typescript-eslint/no-unused-vars': ['warn', { argsIgnorePattern: '^_', varsIgnorePattern: '^_' }],
    },
  },
  {
    // Context modules export a provider and its context on purpose; tests/e2e are not components.
    files: ['**/*.test.*', 'e2e/**', 'src/context/**', 'src/test/**'],
    rules: { 'react-refresh/only-export-components': 'off' },
  },
);

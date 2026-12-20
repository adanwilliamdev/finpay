import '@testing-library/jest-dom/vitest';
import { afterEach } from 'vitest';
import { cleanup } from '@testing-library/react';
// Tests assert on the real pt-BR strings, so the i18n instance must be initialised.
import './i18n';

afterEach(() => cleanup());

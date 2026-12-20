import i18n from 'i18next';
import { initReactI18next } from 'react-i18next';
import ptBR from './pt-BR';

// Single UI language (pt-BR). Strings are looked up with t('section.key'); missing keys fall back
// to the key itself, which makes a gap obvious on screen and in tests instead of blank.
void i18n.use(initReactI18next).init({
  resources: { 'pt-BR': { translation: ptBR } },
  lng: 'pt-BR',
  fallbackLng: 'pt-BR',
  interpolation: { escapeValue: false }, // React already escapes
  returnNull: false,
});

export default i18n;

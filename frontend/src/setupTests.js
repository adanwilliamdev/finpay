import '@testing-library/jest-dom';
import { TextEncoder, TextDecoder } from 'util';

// react-router 7 needs these, and the jsdom environment of Jest 27 (CRA 5) does not provide them.
Object.assign(global, { TextEncoder, TextDecoder });

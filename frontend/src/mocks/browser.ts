import { setupWorker } from 'msw/browser';
import { handlers } from './handlers';

/** Tarayıcıda Service Worker ile ağ isteklerini yakalar (API_MODE=msw). */
export const worker = setupWorker(...handlers);

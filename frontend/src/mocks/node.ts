import { setupServer } from 'msw/node';
import { handlers } from './handlers';

/** Testlerde (Node) aynı handler'lar. Testte `server.use(...)` ile tek bir isteğin yanıtı değiştirilir (stub). */
export const server = setupServer(...handlers);

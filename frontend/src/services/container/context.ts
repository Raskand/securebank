import { createContext } from 'react';
import type { Resolver } from './ServiceContainer';

export const ServiceContainerContext = createContext<Resolver | null>(null);

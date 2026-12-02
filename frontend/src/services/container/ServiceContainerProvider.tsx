import type { ReactNode } from 'react';
import { ServiceContainerContext } from './context';
import type { Resolver } from './ServiceContainer';

type Props = {
  container: Resolver;
  children: ReactNode;
};

/** Container'ı React ağacına verir; bileşenler useService ile servis çeker. */
export function ServiceContainerProvider({ container, children }: Props) {
  return <ServiceContainerContext value={container}>{children}</ServiceContainerContext>;
}

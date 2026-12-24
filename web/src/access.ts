import { session } from './api'

export function canUseConsole(): boolean {
  return session.user?.role === 'owner' || session.user?.role === 'deputy'
}

export function homePath(): string {
  return canUseConsole() ? '/console/members' : '/projects'
}

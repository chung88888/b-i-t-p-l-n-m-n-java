import { createContext, useContext, useEffect, useState, type PropsWithChildren } from 'react'
import { isSessionExpired } from '../routes/access'
import type { AuthSession } from '../services/auth'
import { createPaymentAttempts } from '../services/paymentAttempts'

type SessionState = {
  session: AuthSession | null
  setSession: (session: AuthSession | null) => void
  requireMemberRelogin: () => void
  memberRelogin: boolean
  paymentAttempts: ReturnType<typeof createPaymentAttempts>
}

const SessionContext = createContext<SessionState | null>(null)

export function SessionProvider({ children }: PropsWithChildren) {
  const [session, setSession] = useState<AuthSession | null>(null)
  const [memberRelogin, setMemberRelogin] = useState(false)

  const [paymentAttempts] = useState(createPaymentAttempts)

  useEffect(() => {
    if (!session) return
    setMemberRelogin(false)
    if (isSessionExpired(session.expiresAt)) {
      setSession(null)
      return
    }

    const delay = Date.parse(session.expiresAt) - Date.now()
    const timeoutId = window.setTimeout(() => setSession(null), Math.max(0, delay))
    return () => window.clearTimeout(timeoutId)
  }, [session])

  function requireMemberRelogin() {
    setMemberRelogin(true)
    setSession(null)
  }

  return <SessionContext.Provider value={{ session, setSession, requireMemberRelogin, memberRelogin, paymentAttempts }}>{children}</SessionContext.Provider>
}

export function useSession() {
  const value = useContext(SessionContext)
  if (!value) throw new Error('SessionProvider is missing')
  return value
}

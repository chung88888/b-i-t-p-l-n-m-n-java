import { useState } from 'react'
import { isSessionUnauthorized, toRequestError, type RequestError } from '../../services/auth'

export function useFormAction(onSessionUnauthorized?: () => void) {
  const [error, setError] = useState<RequestError | null>(null)
  const [submitting, setSubmitting] = useState(false)

  async function submit(action: () => Promise<void>) {
    setError(null)
    setSubmitting(true)
    try {
      await action()
    } catch (reason) {
      const failure = toRequestError(reason)
      if (onSessionUnauthorized && isSessionUnauthorized(failure)) onSessionUnauthorized()
      else setError(failure)
    } finally {
      setSubmitting(false)
    }
  }

  return { submit, error, submitting }
}

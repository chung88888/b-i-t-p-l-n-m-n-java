export type PaymentPayload = { amountVnd: string; method: 'CASH' | 'BANK_TRANSFER'; reference: string | null }

export type PaymentAttempt = { key: string; payload: PaymentPayload }

export function createPaymentAttempts(makeKey: () => string = () => crypto.randomUUID()) {
  const pending = new Map<string, PaymentAttempt>()

  function clear(invoiceId: string, key: string) {
    if (pending.get(invoiceId)?.key === key) pending.delete(invoiceId)
  }

  return {
    get(invoiceId: string) {
      return pending.get(invoiceId)
    },
    begin(invoiceId: string, payload: PaymentPayload) {
      const previous = pending.get(invoiceId)
      if (previous) return previous

      const attempt = { key: makeKey(), payload: { ...payload } }
      pending.set(invoiceId, attempt)
      return attempt
    },
    fail(invoiceId: string, key: string, status: number | undefined) {
      if (status && status >= 400 && status < 500 && status !== 408 && status !== 409) clear(invoiceId, key)
    },
    clear,
  }
}

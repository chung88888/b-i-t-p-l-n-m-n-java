import { useEffect, useRef, useState } from 'react'
import type { AxiosRequestConfig } from 'axios'
import { useSession } from '../contexts/SessionContext'
import { api, bearer, isSessionUnauthorized, toRequestError, type RequestError } from './auth'

export type Page<T> = {
  data: T[]
  pagination: { page: number; pageSize: number; totalItems: number; totalPages: number }
}

type Query = Record<string, string | number | boolean | null | undefined>

export function queryPath(path: string, params: Query) {
  const query = new URLSearchParams()
  for (const [key, value] of Object.entries(params)) {
    if (value !== undefined && value !== null && value !== '') query.set(key, String(value))
  }
  return query.size ? `${path}?${query}` : path
}

export async function mutate<T>(token: string, path: string, method: 'POST' | 'PATCH' | 'DELETE', body?: unknown, idempotencyKey?: string) {
  const request: AxiosRequestConfig = { ...bearer(token), url: path, method, data: body }
  if (idempotencyKey) request.headers = { ...request.headers, 'Idempotency-Key': idempotencyKey }
  const { data } = await api.request<{ data: T } | undefined>(request)
  return data?.data as T
}

export function useResource<T>(path: string | null, paged = false) {
  const { session, setSession } = useSession()
  const token = session?.accessToken
  const [revision, setRevision] = useState(0)
  const [result, setResult] = useState<{ path: string; revision: number; data?: T; error?: RequestError }>()

  useEffect(() => {
    if (!token || !path) return
    const request = new AbortController()

    api.get<{ data: T }>(path, { ...bearer(token), signal: request.signal })
      .then(({ data }) => setResult({ path, revision, data: paged ? data as T : data.data }))
      .catch((reason: unknown) => {
        if (request.signal.aborted) return
        const error = toRequestError(reason)
        if (isSessionUnauthorized(error)) setSession(null)
        else setResult({ path, revision, error })
      })

    return () => request.abort()
  }, [token, path, paged, revision, setSession])

  const current = result && result.path === path && result.revision === revision ? result : undefined
  return {
    data: current?.data,
    error: current?.error,
    loading: Boolean(token && path && !current),
    reload: () => setRevision((value) => value + 1),
  }
}

export function useRequestKey() {
  const last = useRef<{ payload: string; key: string } | null>(null)
  return {
    forPayload(payload: unknown) {
      const serialized = JSON.stringify(payload)
      if (last.current?.payload !== serialized) last.current = { payload: serialized, key: crypto.randomUUID() }
      return last.current.key
    },
    clear() { last.current = null },
  }
}

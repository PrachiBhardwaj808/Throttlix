import React, { useCallback, useEffect, useState } from 'react'
import { ConfirmModal } from '../components/ui/ConfirmModal'
import { CopyIcon, RefreshIcon, TrashIcon } from '../components/ui/Icons'
import { StatusBadge } from '../components/ui/StatusBadge'
import { useTelemetry } from '../context/TelemetryContext'
import { fetchApiKeys, fetchClients, generateApiKey, revokeApiKey } from '../services/api'
import type { ApiKeyRecord, ClientRecord, GeneratedApiKeyResponse } from '../types/throttlix'

export const ApiKeysPage: React.FC = () => {
  const { addToast, refreshDashboard } = useTelemetry()
  const [clients, setClients] = useState<ClientRecord[]>([])
  const [keys, setKeys] = useState<ApiKeyRecord[]>([])
  const [loading, setLoading] = useState(true)
  const [error, setError] = useState<string | null>(null)

  const [selectedClientId, setSelectedClientId] = useState<string>('')
  const [keyName, setKeyName] = useState('')
  const [submitting, setSubmitting] = useState(false)
  const [formError, setFormError] = useState<string | null>(null)
  const [newlyGenerated, setNewlyGenerated] = useState<GeneratedApiKeyResponse | null>(null)
  const [pendingRevoke, setPendingRevoke] = useState<ApiKeyRecord | null>(null)

  const loadData = useCallback(async () => {
    setLoading(true)
    try {
      const [clientList, keyList] = await Promise.all([fetchClients(), fetchApiKeys()])
      setClients(clientList)
      setKeys(keyList.filter((k) => k.active))
      setSelectedClientId((prev) => prev || (clientList[0] ? String(clientList[0].clientId) : ''))
      setError(null)
    } catch (err) {
      setError(err instanceof Error ? err.message : 'Failed to load clients and API keys')
    } finally {
      setLoading(false)
    }
  }, [])

  useEffect(() => {
    void loadData()
  }, [loadData])

  const handleGenerate = async (e: React.FormEvent) => {
    e.preventDefault()
    if (!selectedClientId) {
      setFormError('Please select a registered client.')
      return
    }
    if (!keyName.trim()) {
      setFormError('Please enter a descriptive API key name.')
      return
    }
    setFormError(null)
    setSubmitting(true)
    try {
      const created = await generateApiKey({
        clientId: Number(selectedClientId),
        name: keyName.trim(),
      })
      setNewlyGenerated(created)
      setKeyName('')
      addToast({
        type: 'success',
        title: 'API Key Generated',
        description: `Created "${created.name}" for ${created.clientName}. Copy the secret key now.`,
      })
      await loadData()
      void refreshDashboard()
    } catch (err) {
      const msg = err instanceof Error ? err.message : 'Failed to generate API key'
      addToast({ type: 'error', title: 'Key Generation Failed', description: msg })
    } finally {
      setSubmitting(false)
    }
  }

  const handleRevokeConfirmed = async () => {
    if (!pendingRevoke) return
    const target = pendingRevoke
    setPendingRevoke(null)
    try {
      await revokeApiKey(target.apiKeyId)
      addToast({
        type: 'info',
        title: 'API Key Revoked',
        description: `Key "${target.name}" is now revoked and can no longer authenticate.`,
      })
      await loadData()
      void refreshDashboard()
    } catch (err) {
      const msg = err instanceof Error ? err.message : 'Failed to revoke API key'
      addToast({ type: 'error', title: 'Revocation Failed', description: msg })
    }
  }

  const handleCopy = async (value: string) => {
    try {
      await navigator.clipboard.writeText(value)
      addToast({ type: 'success', title: 'Raw API key copied to clipboard' })
    } catch {
      addToast({ type: 'error', title: 'Clipboard copy failed' })
    }
  }

  return (
    <div className="space-y-5">
      {error && (
        <div className="bg-rose-50 border border-rose-200 rounded-lg p-3 flex items-center justify-between gap-3 text-xs text-rose-700">
          <span>{error}</span>
          <button
            type="button"
            onClick={() => void loadData()}
            className="px-2.5 py-1 bg-white border border-rose-200 rounded font-medium hover:bg-rose-100"
          >
            Retry
          </button>
        </div>
      )}

      {newlyGenerated && (
        <div className="bg-[#EFF6FF] border border-blue-200 rounded-lg p-4">
          <div className="flex items-start justify-between gap-3">
            <div>
              <p className="text-sm font-semibold text-[#1E293B]">New API Key Generated — Copy Now</p>
              <p className="text-xs text-[#64748B] mt-0.5">
                This raw secret is shown <strong>only once</strong>. Only its SHA-256 hash is stored in MySQL.
              </p>
            </div>
            <button
              type="button"
              onClick={() => setNewlyGenerated(null)}
              className="text-xs text-[#64748B] hover:text-[#1E293B]"
            >
              Dismiss
            </button>
          </div>
          <div className="mt-3 flex items-center gap-2 bg-white border border-blue-200 rounded-md px-3 py-2">
            <code className="flex-1 text-xs font-mono text-[#1E293B] break-all">{newlyGenerated.rawKey}</code>
            <button
              type="button"
              onClick={() => void handleCopy(newlyGenerated.rawKey)}
              className="inline-flex items-center gap-1 px-2.5 py-1 text-xs font-medium text-[#3B82F6] bg-[#EFF6FF] rounded hover:bg-blue-100 shrink-0"
            >
              <CopyIcon className="w-3.5 h-3.5" />
              Copy
            </button>
          </div>
        </div>
      )}

      <div className="grid grid-cols-1 lg:grid-cols-3 gap-4">
        <div className="space-y-4">
          <div className="bg-white border border-[#E2E8F0] rounded-lg p-4 shadow-xs">
            <h2 className="text-sm font-semibold text-[#1E293B]">Generate API Key</h2>
            <p className="text-xs text-[#64748B] mt-1 mb-3">
              Issues a unique key for a registered client and persists its SHA-256 hash in MySQL.
            </p>

            <form onSubmit={handleGenerate} className="space-y-3">
              <div>
                <label className="block text-xs font-medium text-[#64748B] mb-1">Client *</label>
                <select
                  value={selectedClientId}
                  onChange={(e) => setSelectedClientId(e.target.value)}
                  disabled={clients.length === 0}
                  className="w-full h-9 px-2.5 text-sm bg-white border border-[#E2E8F0] rounded-md focus:outline-none focus:border-[#3B82F6]"
                >
                  {clients.length === 0 ? (
                    <option value="">No clients available</option>
                  ) : (
                    clients.map((c) => (
                      <option key={c.clientId} value={c.clientId}>
                        {c.name} {!c.active ? '(Inactive)' : ''}
                      </option>
                    ))
                  )}
                </select>
              </div>

              <div>
                <label className="block text-xs font-medium text-[#64748B] mb-1">Key Name *</label>
                <input
                  type="text"
                  value={keyName}
                  onChange={(e) => setKeyName(e.target.value)}
                  placeholder="e.g. production-gateway-key"
                  className="w-full h-9 px-3 text-sm bg-white border border-[#E2E8F0] rounded-md focus:outline-none focus:border-[#3B82F6]"
                />
                {formError && <p className="text-xs text-rose-600 mt-1">{formError}</p>}
              </div>

              <button
                type="submit"
                disabled={submitting || clients.length === 0}
                className="w-full h-9 px-3 text-sm font-medium text-white bg-[#3B82F6] rounded-md hover:bg-blue-600 disabled:opacity-50"
              >
                {submitting ? 'Generating...' : 'Generate API Key'}
              </button>
            </form>
          </div>

          <div className="bg-white border border-[#E2E8F0] rounded-lg p-4 shadow-xs">
            <div className="flex items-center justify-between mb-2">
              <h3 className="text-sm font-semibold text-[#1E293B]">Registered Clients</h3>
              <span className="text-xs text-[#64748B]">{clients.length} total</span>
            </div>
            {clients.length === 0 ? (
              <p className="text-xs text-[#64748B] py-4 text-center border border-dashed border-[#E2E8F0] rounded-md">
                {loading ? 'Loading clients...' : 'No clients found in MySQL.'}
              </p>
            ) : (
              <div className="space-y-2">
                {clients.map((c) => (
                  <div key={c.clientId} className="flex items-center justify-between px-2.5 py-2 rounded-md bg-[#F8FAFC] border border-[#E2E8F0] text-xs">
                    <div>
                      <p className="font-medium text-[#1E293B]">{c.name}</p>
                      <p className="text-[11px] text-[#64748B]">ID #{c.clientId}</p>
                    </div>
                    <StatusBadge variant={c.active ? 'success' : 'danger'}>
                      {c.active ? 'Active' : 'Inactive'}
                    </StatusBadge>
                  </div>
                ))}
              </div>
            )}
          </div>
        </div>

        <div className="lg:col-span-2 bg-white border border-[#E2E8F0] rounded-lg p-4 shadow-xs overflow-hidden">
          <div className="flex items-center justify-between mb-3">
            <div>
              <h2 className="text-sm font-semibold text-[#1E293B]">API Keys</h2>
              <p className="text-xs text-[#64748B]">Stored key metadata from MySQL (hashes and raw secrets hidden)</p>
            </div>
            <button
              type="button"
              onClick={() => void loadData()}
              disabled={loading}
              className="inline-flex items-center gap-1.5 px-2.5 py-1 text-xs font-medium text-[#64748B] bg-white border border-[#E2E8F0] rounded-md hover:bg-slate-50"
            >
              <RefreshIcon className={`w-3.5 h-3.5 ${loading ? 'animate-spin' : ''}`} />
              Refresh
            </button>
          </div>

          {loading && keys.length === 0 ? (
            <div className="py-12 text-center text-xs text-[#64748B]">Loading API keys...</div>
          ) : keys.length === 0 ? (
            <div className="py-12 text-center text-xs text-[#64748B] border border-dashed border-[#E2E8F0] rounded-md">
              No API keys registered in MySQL yet. Generate one using the form on the left.
            </div>
          ) : (
            <div className="overflow-x-auto">
              <table className="w-full text-left border-collapse">
                <thead>
                  <tr className="border-b border-[#E2E8F0] text-xs font-medium text-[#64748B]">
                    <th className="py-2 pr-3">ID</th>
                    <th className="py-2 pr-3">Key Name</th>
                    <th className="py-2 pr-3">Client</th>
                    <th className="py-2 pr-3">Status</th>
                    <th className="py-2 pr-3">Created</th>
                    <th className="py-2 text-right">Action</th>
                  </tr>
                </thead>
                <tbody className="divide-y divide-[#E2E8F0] text-xs">
                  {keys.map((item) => (
                    <tr key={item.apiKeyId} className="hover:bg-slate-50">
                      <td className="py-2.5 pr-3 text-[#64748B]">#{item.apiKeyId}</td>
                      <td className="py-2.5 pr-3 font-medium text-[#1E293B]">{item.name}</td>
                      <td className="py-2.5 pr-3 text-[#1E293B]">{item.clientName}</td>
                      <td className="py-2.5 pr-3">
                        {item.active ? (
                          <StatusBadge variant="success">Active</StatusBadge>
                        ) : (
                          <StatusBadge variant="danger">Revoked</StatusBadge>
                        )}
                      </td>
                      <td className="py-2.5 pr-3 text-[#64748B] whitespace-nowrap">
                        {new Date(item.createdAt).toLocaleString()}
                      </td>
                      <td className="py-2.5 text-right">
                        {item.active ? (
                          <button
                            type="button"
                            onClick={() => setPendingRevoke(item)}
                            className="inline-flex items-center gap-1 px-2 py-1 rounded text-rose-600 hover:bg-rose-50 font-medium"
                            title="Revoke API key"
                          >
                            <TrashIcon className="w-3.5 h-3.5" />
                            Revoke
                          </button>
                        ) : (
                          <span className="text-[#64748B]">Revoked</span>
                        )}
                      </td>
                    </tr>
                  ))}
                </tbody>
              </table>
            </div>
          )}
        </div>
      </div>

      <ConfirmModal
        open={pendingRevoke !== null}
        title="Revoke API Key"
        message={`Revoke "${pendingRevoke?.name}" for client "${pendingRevoke?.clientName}"? It will immediately fail authentication (HTTP 401) on all protected endpoints.`}
        confirmLabel="Revoke Key"
        onCancel={() => setPendingRevoke(null)}
        onConfirm={() => void handleRevokeConfirmed()}
      />
    </div>
  )
}

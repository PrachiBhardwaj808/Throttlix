import React, { useState } from 'react'
import { BackendGapBanner } from '../components/ui/BackendGapBanner'
import { ConfirmModal } from '../components/ui/ConfirmModal'
import { CopyIcon, TrashIcon } from '../components/ui/Icons'
import { StatusBadge } from '../components/ui/StatusBadge'
import { useTelemetry } from '../context/TelemetryContext'

export const ApiKeysPage: React.FC = () => {
  const { observedKeys, executeGatewayCall, removeObservedKey, requestLoading, addToast } = useTelemetry()
  const [apiKeyInput, setApiKeyInput] = useState('')
  const [labelInput, setLabelInput] = useState('')
  const [validationError, setValidationError] = useState<string | null>(null)
  const [pendingDeleteId, setPendingDeleteId] = useState<string | null>(null)

  const handleValidateKey = async (e: React.FormEvent) => {
    e.preventDefault()
    if (!apiKeyInput.trim()) {
      setValidationError('Please enter an API key to validate against /api/limit.')
      return
    }
    setValidationError(null)
    await executeGatewayCall({
      endpoint: '/api/limit',
      method: 'GET',
      apiKey: apiKeyInput.trim(),
      label: labelInput.trim() || undefined,
    })
    setApiKeyInput('')
    setLabelInput('')
  }

  const handleCopy = async (value: string) => {
    try {
      await navigator.clipboard.writeText(value)
      addToast({ type: 'success', title: 'Copied API key to clipboard' })
    } catch {
      addToast({ type: 'error', title: 'Clipboard copy failed' })
    }
  }

  return (
    <div className="space-y-5">
      <BackendGapBanner
        title="Backend Key & Client Management Endpoints Not Implemented"
        missingEndpoints={['GET /api/keys', 'POST /api/keys', 'DELETE /api/keys/{id}', 'GET /api/clients']}
        details="ApiKeyDAO and ClientDAO exist in the Java JDBC layer, but no HTTP servlet or GatewayServer route currently exposes key generation, listing, or server-side revocation. You can validate any active or revoked X-API-Key against the live GET /api/limit endpoint below."
      />

      <div className="grid grid-cols-1 lg:grid-cols-3 gap-4">
        <div className="bg-white border border-[#E2E8F0] rounded-lg p-4 shadow-xs">
          <h2 className="text-sm font-semibold text-[#1E293B]">Validate API Key via Gateway</h2>
          <p className="text-xs text-[#64748B] mt-1 mb-3">
            Probes <code className="font-mono">GET /api/limit</code> to verify key status and resolve its client &amp; policy.
          </p>

          <form onSubmit={handleValidateKey} className="space-y-3">
            <div>
              <label className="block text-xs font-medium text-[#64748B] mb-1">Label (optional)</label>
              <input
                type="text"
                value={labelInput}
                onChange={(e) => setLabelInput(e.target.value)}
                placeholder="e.g. Analytics Service Key"
                className="w-full h-9 px-3 text-sm bg-white border border-[#E2E8F0] rounded-md focus:outline-none focus:border-[#3B82F6]"
              />
            </div>

            <div>
              <label className="block text-xs font-medium text-[#64748B] mb-1">X-API-Key *</label>
              <input
                type="password"
                value={apiKeyInput}
                onChange={(e) => setApiKeyInput(e.target.value)}
                placeholder="e.g. thx-test-key-1"
                className="w-full h-9 px-3 text-sm font-mono bg-white border border-[#E2E8F0] rounded-md focus:outline-none focus:border-[#3B82F6]"
              />
              {validationError && <p className="text-xs text-rose-600 mt-1">{validationError}</p>}
            </div>

            <button
              type="submit"
              disabled={requestLoading}
              className="w-full h-9 px-3 text-sm font-medium text-white bg-[#3B82F6] rounded-md hover:bg-blue-600 disabled:opacity-50"
            >
              {requestLoading ? 'Validating...' : 'Validate & Track Key'}
            </button>

            <div className="pt-2 border-t border-[#E2E8F0]">
              <button
                type="button"
                disabled
                className="w-full h-9 px-3 text-xs font-medium text-[#64748B] bg-slate-100 border border-[#E2E8F0] rounded-md cursor-not-allowed"
                title="Requires POST /api/keys on backend"
              >
                Generate New Key (Requires POST /api/keys)
              </button>
            </div>
          </form>
        </div>

        <div className="lg:col-span-2 bg-white border border-[#E2E8F0] rounded-lg p-4 shadow-xs overflow-hidden">
          <div className="flex items-center justify-between mb-3">
            <div>
              <h2 className="text-sm font-semibold text-[#1E293B]">Verified &amp; Observed API Keys</h2>
              <p className="text-xs text-[#64748B]">Keys tested against the backend gateway in this browser</p>
            </div>
            <span className="text-xs text-[#64748B]">{observedKeys.length} keys</span>
          </div>

          {observedKeys.length === 0 ? (
            <div className="py-12 text-center text-xs text-[#64748B] border border-dashed border-[#E2E8F0] rounded-md">
              No API keys validated yet. Test a key on the left (such as <code className="font-mono">thx-test-key-1</code> or <code className="font-mono">thx-test-key-2</code>).
            </div>
          ) : (
            <div className="overflow-x-auto">
              <table className="w-full text-left border-collapse">
                <thead>
                  <tr className="border-b border-[#E2E8F0] text-xs font-medium text-[#64748B]">
                    <th className="py-2 pr-3">Client / Label</th>
                    <th className="py-2 pr-3">Masked Key</th>
                    <th className="py-2 pr-3">Status</th>
                    <th className="py-2 pr-3">Policy</th>
                    <th className="py-2 pr-3">Last Checked</th>
                    <th className="py-2 text-right">Actions</th>
                  </tr>
                </thead>
                <tbody className="divide-y divide-[#E2E8F0] text-xs">
                  {observedKeys.map((item) => (
                    <tr key={item.id} className="hover:bg-slate-50">
                      <td className="py-2.5 pr-3">
                        <p className="font-medium text-[#1E293B]">{item.clientId || item.label}</p>
                        {item.clientId && item.label !== item.clientId && (
                          <p className="text-[11px] text-[#64748B]">{item.label}</p>
                        )}
                      </td>
                      <td className="py-2.5 pr-3 font-mono text-[#1E293B]">{item.maskedKey}</td>
                      <td className="py-2.5 pr-3">
                        {item.status === 'ACTIVE' ? (
                          <StatusBadge variant="success">Active</StatusBadge>
                        ) : item.status === 'INVALID_OR_REVOKED' ? (
                          <StatusBadge variant="danger">Revoked / Invalid</StatusBadge>
                        ) : (
                          <StatusBadge variant="neutral">Unknown</StatusBadge>
                        )}
                      </td>
                      <td className="py-2.5 pr-3 text-[#64748B]">
                        {item.algorithm ? `${item.algorithm} (${item.limit ?? '—'})` : '—'}
                      </td>
                      <td className="py-2.5 pr-3 text-[#64748B] whitespace-nowrap">
                        {new Date(item.lastCheckedAt).toLocaleTimeString()}
                      </td>
                      <td className="py-2.5 text-right">
                        <div className="inline-flex items-center gap-1">
                          {item.rawKey && (
                            <button
                              type="button"
                              onClick={() => void handleCopy(item.rawKey!)}
                              className="p-1.5 rounded text-[#64748B] hover:text-[#3B82F6] hover:bg-[#EFF6FF]"
                              title="Copy API key"
                            >
                              <CopyIcon className="w-3.5 h-3.5" />
                            </button>
                          )}
                          <button
                            type="button"
                            onClick={() => setPendingDeleteId(item.id)}
                            className="p-1.5 rounded text-[#64748B] hover:text-rose-600 hover:bg-rose-50"
                            title="Remove from local view"
                          >
                            <TrashIcon className="w-3.5 h-3.5" />
                          </button>
                        </div>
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
        open={pendingDeleteId !== null}
        title="Remove Key from Local View"
        message="This removes the key from your browser's verified key list. Server-side revocation requires a backend DELETE /api/keys endpoint."
        confirmLabel="Remove"
        onCancel={() => setPendingDeleteId(null)}
        onConfirm={() => {
          if (pendingDeleteId) removeObservedKey(pendingDeleteId)
          setPendingDeleteId(null)
        }}
      />
    </div>
  )
}

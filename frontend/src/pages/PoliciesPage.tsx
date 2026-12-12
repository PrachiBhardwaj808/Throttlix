import React, { useCallback, useEffect, useState } from 'react'
import { ConfirmModal } from '../components/ui/ConfirmModal'
import { RefreshIcon, TrashIcon } from '../components/ui/Icons'
import { StatusBadge } from '../components/ui/StatusBadge'
import { useTelemetry } from '../context/TelemetryContext'
import {
  assignPolicy,
  createPolicy,
  deletePolicy,
  fetchClients,
  fetchPolicies,
  updatePolicy,
} from '../services/api'
import type { AlgorithmType, ClientRecord, PolicyPayload, PolicyRecord } from '../types/throttlix'

export const PoliciesPage: React.FC = () => {
  const { addToast } = useTelemetry()
  const [policies, setPolicies] = useState<PolicyRecord[]>([])
  const [clients, setClients] = useState<ClientRecord[]>([])
  const [loading, setLoading] = useState(true)
  const [error, setError] = useState<string | null>(null)

  const [editingId, setEditingId] = useState<number | null>(null)
  const [name, setName] = useState('')
  const [algorithm, setAlgorithm] = useState<AlgorithmType>('TOKEN_BUCKET')
  const [requestLimit, setRequestLimit] = useState('10')
  const [refillTokens, setRefillTokens] = useState('5')
  const [refillInterval, setRefillInterval] = useState('1')
  const [refillUnit, setRefillUnit] = useState<'ms' | 's'>('s')
  const [windowSeconds, setWindowSeconds] = useState('10')
  const [enabled, setEnabled] = useState(true)
  const [assignClientId, setAssignClientId] = useState('')
  const [submitting, setSubmitting] = useState(false)
  const [formError, setFormError] = useState<string | null>(null)

  const [pendingDelete, setPendingDelete] = useState<PolicyRecord | null>(null)
  const [assignMap, setAssignMap] = useState<Record<number, string>>({})

  const loadData = useCallback(async () => {
    setLoading(true)
    try {
      const [polList, cliList] = await Promise.all([fetchPolicies(), fetchClients()])
      setPolicies(polList)
      setClients(cliList)
      setError(null)
    } catch (err) {
      setError(err instanceof Error ? err.message : 'Failed to load policies')
    } finally {
      setLoading(false)
    }
  }, [])

  useEffect(() => {
    void loadData()
  }, [loadData])

  const resetForm = () => {
    setEditingId(null)
    setName('')
    setAlgorithm('TOKEN_BUCKET')
    setRequestLimit('10')
    setRefillTokens('5')
    setRefillInterval('1')
    setRefillUnit('s')
    setWindowSeconds('10')
    setEnabled(true)
    setAssignClientId('')
    setFormError(null)
  }

  const startEdit = (pol: PolicyRecord) => {
    setEditingId(pol.policyId)
    setName(pol.name)
    setAlgorithm(pol.algorithm)
    setRequestLimit(String(pol.requestLimit))
    if (pol.algorithm === 'TOKEN_BUCKET') {
      setRefillTokens(String(pol.refillTokens ?? 1))
      const ms = pol.refillDurationMillis ?? 1000
      if (ms >= 1000 && ms % 1000 === 0) {
        setRefillUnit('s')
        setRefillInterval(String(ms / 1000))
      } else {
        setRefillUnit('ms')
        setRefillInterval(String(ms))
      }
    } else {
      setWindowSeconds(String(pol.windowSeconds || 10))
    }
    setEnabled(pol.enabled)
    setAssignClientId('')
    setFormError(null)
  }

  const handleSubmit = async (e: React.FormEvent) => {
    e.preventDefault()
    if (!name.trim()) {
      setFormError('Policy name is required.')
      return
    }
    const limitNum = Number(requestLimit)
    if (!Number.isInteger(limitNum) || limitNum <= 0) {
      setFormError('Capacity / maximum requests must be a positive integer.')
      return
    }

    const payload: PolicyPayload = {
      name: name.trim(),
      algorithm,
      requestLimit: limitNum,
      enabled,
      assignClientId: assignClientId ? Number(assignClientId) : undefined,
    }

    if (algorithm === 'TOKEN_BUCKET') {
      const rTok = Number(refillTokens)
      const rInt = Number(refillInterval)
      if (!Number.isInteger(rTok) || rTok <= 0 || !Number.isFinite(rInt) || rInt <= 0) {
        setFormError('Refill tokens and interval must be positive numbers.')
        return
      }
      payload.refillTokens = rTok
      payload.refillDurationMillis = refillUnit === 's' ? Math.round(rInt * 1000) : Math.round(rInt)
    } else {
      const win = Number(windowSeconds)
      if (!Number.isInteger(win) || win <= 0) {
        setFormError('Window duration (seconds) must be a positive integer.')
        return
      }
      payload.windowSeconds = win
    }

    setFormError(null)
    setSubmitting(true)
    try {
      if (editingId !== null) {
        await updatePolicy(editingId, payload)
        addToast({ type: 'success', title: 'Policy Updated', description: `"${payload.name}" saved to MySQL.` })
      } else {
        await createPolicy(payload)
        addToast({ type: 'success', title: 'Policy Created', description: `"${payload.name}" saved to MySQL.` })
      }
      resetForm()
      await loadData()
    } catch (err) {
      const msg = err instanceof Error ? err.message : 'Failed to save policy'
      addToast({ type: 'error', title: 'Policy Save Failed', description: msg })
    } finally {
      setSubmitting(false)
    }
  }

  const handleAssign = async (policyId: number) => {
    const clientIdStr = assignMap[policyId]
    if (!clientIdStr) return
    try {
      await assignPolicy(policyId, Number(clientIdStr))
      addToast({ type: 'success', title: 'Policy Assigned', description: 'Client policy assignment updated in MySQL.' })
      await loadData()
    } catch (err) {
      const msg = err instanceof Error ? err.message : 'Assignment failed'
      addToast({ type: 'error', title: 'Assignment Failed', description: msg })
    }
  }

  const handleDeleteConfirmed = async () => {
    if (!pendingDelete) return
    const target = pendingDelete
    setPendingDelete(null)
    try {
      await deletePolicy(target.policyId)
      addToast({ type: 'info', title: 'Policy Deleted', description: `Policy "${target.name}" deleted.` })
      if (editingId === target.policyId) resetForm()
      await loadData()
    } catch (err) {
      const msg = err instanceof Error ? err.message : 'Failed to delete policy'
      addToast({ type: 'error', title: 'Delete Blocked', description: msg })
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

      <div className="grid grid-cols-1 lg:grid-cols-3 gap-4">
        <div className="bg-white border border-[#E2E8F0] rounded-lg p-4 shadow-xs">
          <div className="flex items-center justify-between mb-1">
            <h2 className="text-sm font-semibold text-[#1E293B]">
              {editingId !== null ? `Edit Policy #${editingId}` : 'Create Policy'}
            </h2>
            {editingId !== null && (
              <button type="button" onClick={resetForm} className="text-xs text-[#3B82F6] hover:underline">
                Cancel Edit
              </button>
            )}
          </div>
          <p className="text-xs text-[#64748B] mb-3">
            Configure Token Bucket or Sliding Window parameters in MySQL.
          </p>

          <form onSubmit={handleSubmit} className="space-y-3">
            <div>
              <label className="block text-xs font-medium text-[#64748B] mb-1">Policy Name *</label>
              <input
                type="text"
                value={name}
                onChange={(e) => setName(e.target.value)}
                placeholder="e.g. standard-api-tier"
                className="w-full h-9 px-3 text-sm bg-white border border-[#E2E8F0] rounded-md focus:outline-none focus:border-[#3B82F6]"
              />
            </div>

            <div>
              <label className="block text-xs font-medium text-[#64748B] mb-1">Algorithm *</label>
              <select
                value={algorithm}
                onChange={(e) => setAlgorithm(e.target.value as AlgorithmType)}
                className="w-full h-9 px-2.5 text-sm bg-white border border-[#E2E8F0] rounded-md focus:outline-none focus:border-[#3B82F6]"
              >
                <option value="TOKEN_BUCKET">Token Bucket</option>
                <option value="SLIDING_WINDOW">Sliding Window</option>
              </select>
            </div>

            {algorithm === 'TOKEN_BUCKET' ? (
              <>
                <div>
                  <label className="block text-xs font-medium text-[#64748B] mb-1">Bucket Capacity *</label>
                  <input
                    type="number"
                    min={1}
                    value={requestLimit}
                    onChange={(e) => setRequestLimit(e.target.value)}
                    className="w-full h-9 px-3 text-sm bg-white border border-[#E2E8F0] rounded-md focus:outline-none focus:border-[#3B82F6]"
                  />
                </div>
                <div className="grid grid-cols-3 gap-2">
                  <div>
                    <label className="block text-xs font-medium text-[#64748B] mb-1">Refill Rate *</label>
                    <input
                      type="number"
                      min={1}
                      value={refillTokens}
                      onChange={(e) => setRefillTokens(e.target.value)}
                      className="w-full h-9 px-2.5 text-sm bg-white border border-[#E2E8F0] rounded-md focus:outline-none focus:border-[#3B82F6]"
                    />
                  </div>
                  <div>
                    <label className="block text-xs font-medium text-[#64748B] mb-1">Interval *</label>
                    <input
                      type="number"
                      min={1}
                      value={refillInterval}
                      onChange={(e) => setRefillInterval(e.target.value)}
                      className="w-full h-9 px-2.5 text-sm bg-white border border-[#E2E8F0] rounded-md focus:outline-none focus:border-[#3B82F6]"
                    />
                  </div>
                  <div>
                    <label className="block text-xs font-medium text-[#64748B] mb-1">Unit</label>
                    <select
                      value={refillUnit}
                      onChange={(e) => setRefillUnit(e.target.value as 'ms' | 's')}
                      className="w-full h-9 px-2 text-sm bg-white border border-[#E2E8F0] rounded-md focus:outline-none focus:border-[#3B82F6]"
                    >
                      <option value="s">sec</option>
                      <option value="ms">ms</option>
                    </select>
                  </div>
                </div>
              </>
            ) : (
              <div className="grid grid-cols-2 gap-2">
                <div>
                  <label className="block text-xs font-medium text-[#64748B] mb-1">Max Requests *</label>
                  <input
                    type="number"
                    min={1}
                    value={requestLimit}
                    onChange={(e) => setRequestLimit(e.target.value)}
                    className="w-full h-9 px-3 text-sm bg-white border border-[#E2E8F0] rounded-md focus:outline-none focus:border-[#3B82F6]"
                  />
                </div>
                <div>
                  <label className="block text-xs font-medium text-[#64748B] mb-1">Time Window (s) *</label>
                  <input
                    type="number"
                    min={1}
                    value={windowSeconds}
                    onChange={(e) => setWindowSeconds(e.target.value)}
                    className="w-full h-9 px-3 text-sm bg-white border border-[#E2E8F0] rounded-md focus:outline-none focus:border-[#3B82F6]"
                  />
                </div>
              </div>
            )}

            <div>
              <label className="block text-xs font-medium text-[#64748B] mb-1">Assign to Client (optional)</label>
              <select
                value={assignClientId}
                onChange={(e) => setAssignClientId(e.target.value)}
                className="w-full h-9 px-2.5 text-sm bg-white border border-[#E2E8F0] rounded-md focus:outline-none focus:border-[#3B82F6]"
              >
                <option value="">Do not assign now</option>
                {clients.map((c) => (
                  <option key={c.clientId} value={c.clientId}>
                    {c.name}
                  </option>
                ))}
              </select>
            </div>

            <label className="flex items-center gap-2 text-xs text-[#1E293B]">
              <input
                type="checkbox"
                checked={enabled}
                onChange={(e) => setEnabled(e.target.checked)}
                className="rounded border-[#E2E8F0]"
              />
              Policy Enabled
            </label>

            {formError && <p className="text-xs text-rose-600">{formError}</p>}

            <button
              type="submit"
              disabled={submitting}
              className="w-full h-9 px-3 text-sm font-medium text-white bg-[#3B82F6] rounded-md hover:bg-blue-600 disabled:opacity-50"
            >
              {submitting ? 'Saving...' : editingId !== null ? 'Update Policy' : 'Create Policy'}
            </button>
          </form>
        </div>

        <div className="lg:col-span-2 bg-white border border-[#E2E8F0] rounded-lg p-4 shadow-xs overflow-hidden">
          <div className="flex items-center justify-between mb-3">
            <div>
              <h2 className="text-sm font-semibold text-[#1E293B]">Rate Limit Policies</h2>
              <p className="text-xs text-[#64748B]">Persisted policies and client assignments from MySQL</p>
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

          {loading && policies.length === 0 ? (
            <div className="py-12 text-center text-xs text-[#64748B]">Loading policies...</div>
          ) : policies.length === 0 ? (
            <div className="py-12 text-center text-xs text-[#64748B] border border-dashed border-[#E2E8F0] rounded-md">
              No rate limit policies found in MySQL. Create one on the left.
            </div>
          ) : (
            <div className="overflow-x-auto">
              <table className="w-full text-left border-collapse">
                <thead>
                  <tr className="border-b border-[#E2E8F0] text-xs font-medium text-[#64748B]">
                    <th className="py-2 pr-3">Name</th>
                    <th className="py-2 pr-3">Algorithm</th>
                    <th className="py-2 pr-3">Parameters</th>
                    <th className="py-2 pr-3">Assigned Clients</th>
                    <th className="py-2 pr-3">Status</th>
                    <th className="py-2 text-right">Actions</th>
                  </tr>
                </thead>
                <tbody className="divide-y divide-[#E2E8F0] text-xs">
                  {policies.map((pol) => (
                    <tr key={pol.policyId} className="hover:bg-slate-50">
                      <td className="py-2.5 pr-3">
                        <p className="font-medium text-[#1E293B]">{pol.name}</p>
                        <p className="text-[11px] text-[#64748B]">ID #{pol.policyId}</p>
                      </td>
                      <td className="py-2.5 pr-3">
                        <StatusBadge variant="info">{pol.algorithm}</StatusBadge>
                      </td>
                      <td className="py-2.5 pr-3 text-[#1E293B]">
                        {pol.algorithm === 'TOKEN_BUCKET'
                          ? `Cap ${pol.requestLimit} · +${pol.refillTokens ?? 0} / ${pol.refillDurationMillis ?? 0}ms`
                          : `${pol.requestLimit} req / ${pol.windowSeconds}s`}
                      </td>
                      <td className="py-2.5 pr-3">
                        <div className="flex flex-col gap-1">
                          {pol.assignedClients.length > 0 ? (
                            <span className="text-[#1E293B]">{pol.assignedClients.join(', ')}</span>
                          ) : (
                            <span className="text-[#64748B]">Unassigned</span>
                          )}
                          {clients.length > 0 && (
                            <div className="flex items-center gap-1">
                              <select
                                value={assignMap[pol.policyId] || ''}
                                onChange={(e) => setAssignMap((prev) => ({ ...prev, [pol.policyId]: e.target.value }))}
                                className="h-7 px-1.5 text-[11px] bg-white border border-[#E2E8F0] rounded"
                              >
                                <option value="">Assign client...</option>
                                {clients.map((c) => (
                                  <option key={c.clientId} value={c.clientId}>
                                    {c.name}
                                  </option>
                                ))}
                              </select>
                              <button
                                type="button"
                                onClick={() => void handleAssign(pol.policyId)}
                                disabled={!assignMap[pol.policyId]}
                                className="h-7 px-2 text-[11px] font-medium text-[#3B82F6] bg-[#EFF6FF] rounded hover:bg-blue-100 disabled:opacity-40"
                              >
                                Assign
                              </button>
                            </div>
                          )}
                        </div>
                      </td>
                      <td className="py-2.5 pr-3">
                        <StatusBadge variant={pol.enabled ? 'success' : 'neutral'}>
                          {pol.enabled ? 'Enabled' : 'Disabled'}
                        </StatusBadge>
                      </td>
                      <td className="py-2.5 text-right whitespace-nowrap">
                        <div className="inline-flex items-center gap-1.5">
                          <button
                            type="button"
                            onClick={() => startEdit(pol)}
                            className="px-2 py-1 rounded text-[#3B82F6] hover:bg-[#EFF6FF] font-medium"
                          >
                            Edit
                          </button>
                          <button
                            type="button"
                            onClick={() => setPendingDelete(pol)}
                            className="p-1 rounded text-[#64748B] hover:text-rose-600 hover:bg-rose-50"
                            title="Delete policy"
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
        open={pendingDelete !== null}
        title="Delete Policy"
        message={`Delete policy "${pendingDelete?.name}"? Policies still assigned to clients cannot be deleted.`}
        confirmLabel="Delete"
        onCancel={() => setPendingDelete(null)}
        onConfirm={() => void handleDeleteConfirmed()}
      />
    </div>
  )
}

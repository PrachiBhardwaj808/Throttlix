import React from 'react'
import { useTelemetry } from '../../context/TelemetryContext'

export const ToastContainer: React.FC = () => {
  const { toasts, dismissToast } = useTelemetry()

  if (toasts.length === 0) return null

  const styleMap = {
    success: 'bg-white border-l-4 border-l-emerald-500 border-[#E2E8F0]',
    warning: 'bg-white border-l-4 border-l-amber-500 border-[#E2E8F0]',
    error: 'bg-white border-l-4 border-l-rose-500 border-[#E2E8F0]',
    info: 'bg-white border-l-4 border-l-[#3B82F6] border-[#E2E8F0]',
  }

  return (
    <div className="fixed bottom-4 right-4 z-50 flex flex-col gap-2 max-w-sm w-full pointer-events-none">
      {toasts.map((toast) => (
        <div
          key={toast.id}
          className={`pointer-events-auto rounded-md border shadow-sm p-3 flex items-start justify-between gap-3 ${styleMap[toast.type]}`}
        >
          <div className="min-w-0">
            <p className="text-sm font-medium text-[#1E293B]">{toast.title}</p>
            {toast.description && (
              <p className="text-xs text-[#64748B] mt-0.5 break-words">{toast.description}</p>
            )}
          </div>
          <button
            type="button"
            onClick={() => dismissToast(toast.id)}
            className="text-xs text-[#64748B] hover:text-[#1E293B] shrink-0 px-1"
            aria-label="Dismiss notification"
          >
            ✕
          </button>
        </div>
      ))}
    </div>
  )
}

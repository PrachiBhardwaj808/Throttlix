import React from 'react'

export const StatusBadge: React.FC<{
  variant: 'success' | 'warning' | 'danger' | 'info' | 'neutral'
  children: React.ReactNode
}> = ({ variant, children }) => {
  const styles: Record<typeof variant, string> = {
    success: 'bg-emerald-50 text-emerald-700 border-emerald-200',
    warning: 'bg-amber-50 text-amber-700 border-amber-200',
    danger: 'bg-rose-50 text-rose-700 border-rose-200',
    info: 'bg-[#EFF6FF] text-[#1D4ED8] border-blue-200',
    neutral: 'bg-slate-100 text-[#64748B] border-[#E2E8F0]',
  }

  return (
    <span className={`inline-flex items-center px-2 py-0.5 text-xs font-medium rounded border ${styles[variant]}`}>
      {children}
    </span>
  )
}

export function httpStatusVariant(statusCode: number): 'success' | 'warning' | 'danger' | 'neutral' {
  if (statusCode >= 200 && statusCode < 300) return 'success'
  if (statusCode === 429) return 'warning'
  if (statusCode >= 400 || statusCode === 0) return 'danger'
  return 'neutral'
}

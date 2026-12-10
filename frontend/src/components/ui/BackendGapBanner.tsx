import React from 'react'
import { InfoIcon } from './Icons'

interface BackendGapBannerProps {
  title: string
  missingEndpoints: string[]
  details: string
}

export const BackendGapBanner: React.FC<BackendGapBannerProps> = ({
  title,
  missingEndpoints,
  details,
}) => {
  return (
    <div className="bg-[#EFF6FF] border border-blue-200 rounded-lg p-4 flex items-start gap-3">
      <InfoIcon className="w-5 h-5 text-[#3B82F6] shrink-0 mt-0.5" />
      <div className="text-sm">
        <p className="font-semibold text-[#1E293B]">{title}</p>
        <p className="text-[#64748B] mt-1">{details}</p>
        <div className="flex flex-wrap gap-1.5 mt-2">
          {missingEndpoints.map((ep) => (
            <code
              key={ep}
              className="px-2 py-0.5 text-xs bg-white border border-blue-200 rounded text-[#1D4ED8] font-mono"
            >
              {ep}
            </code>
          ))}
        </div>
      </div>
    </div>
  )
}

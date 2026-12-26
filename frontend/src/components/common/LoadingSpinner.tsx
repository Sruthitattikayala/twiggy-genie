import { Loader2 } from 'lucide-react'

interface LoadingSpinnerProps {
  label?: string
  fullScreen?: boolean
}

export function LoadingSpinner({
  label = 'Loading...',
  fullScreen = false,
}: LoadingSpinnerProps) {
  const content = (
    <div className="flex flex-col items-center justify-center gap-3 py-12 text-muted">
      <Loader2 className="h-7 w-7 animate-spin text-orange-primary" aria-hidden="true" />
      <p className="text-sm font-medium">{label}</p>
    </div>
  )

  if (fullScreen) {
    return (
      <div className="flex min-h-screen items-center justify-center bg-cream">
        {content}
      </div>
    )
  }

  return content
}

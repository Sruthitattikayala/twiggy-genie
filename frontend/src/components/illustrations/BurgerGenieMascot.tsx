export type GenieMood = 'idle' | 'wave' | 'happy' | 'celebrate'

interface BurgerGenieMascotProps {
  mood?: GenieMood
  size?: number
  className?: string
}

/**
 * Custom 3D Pixar-style Burger Genie mascot wearing a chef hat with an orange cloche badge.
 * Uses mix-blend-multiply on the pure-white source asset so it blends cleanly onto warm cream/white surfaces.
 */
export function BurgerGenieMascot({
  mood = 'idle',
  size = 140,
  className = '',
}: BurgerGenieMascotProps) {
  return (
    <span
      className={`relative inline-flex shrink-0 items-center justify-center ${className}`}
      style={{ width: size, height: size }}
    >
      {mood === 'celebrate' && (
        <span
          className="pointer-events-none absolute inset-0 rounded-full bg-amber-accent/20 blur-md"
          aria-hidden="true"
        />
      )}
      <img
        src="/images/burger-genie.jpg"
        alt="Twiggy Genie cute burger mascot wearing a chef hat"
        width={size}
        height={size}
        draggable={false}
        className="h-full w-full select-none object-contain mix-blend-multiply"
      />
    </span>
  )
}

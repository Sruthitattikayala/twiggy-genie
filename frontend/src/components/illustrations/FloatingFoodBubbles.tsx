/**
 * Soft white-bordered floating food bubbles surrounding the hero Burger Genie mascot,
 * matching the approved warm cream & orange mockup.
 */
export function FloatingFoodBubbles() {
  const bubbles = [
    { emoji: '🧋', label: 'Bubble Tea', pos: 'top-16 -left-6 sm:-left-10', anim: 'animate-tg-float-alt', delay: '0.4s', size: 'h-12 w-12 text-2xl' },
    { emoji: '🍕', label: 'Pizza', pos: '-top-2 left-8 sm:left-14', anim: 'animate-tg-float', delay: '0s', size: 'h-14 w-14 text-3xl' },
    { emoji: '🍟', label: 'Fries', pos: 'bottom-4 left-4 sm:left-10', anim: 'animate-tg-float', delay: '1.1s', size: 'h-13 w-13 text-2xl' },
    { emoji: '🍟', label: 'Crispy Fries', pos: 'top-4 right-2 sm:right-6', anim: 'animate-tg-float-alt', delay: '0.7s', size: 'h-12 w-12 text-2xl' },
    { emoji: '🍰', label: 'Dessert', pos: 'bottom-12 right-0 sm:right-4', anim: 'animate-tg-float', delay: '1.4s', size: 'h-11 w-11 text-xl' },
  ]

  return (
    <div className="pointer-events-none absolute inset-0" aria-hidden="true">
      {bubbles.map((b) => (
        <span
          key={b.label}
          style={{ animationDelay: b.delay }}
          className={`absolute flex items-center justify-center rounded-full border-2 border-white bg-white/80 shadow-[0_10px_25px_-6px_rgba(242,100,25,0.22)] backdrop-blur-xs ${b.size} ${b.pos} ${b.anim}`}
        >
          {b.emoji}
        </span>
      ))}
      <span className="animate-tg-twinkle absolute top-14 left-1/3 text-lg font-bold text-amber-accent">
        ✦
      </span>
      <span
        className="animate-tg-twinkle absolute right-14 bottom-6 text-base font-bold text-amber-accent"
        style={{ animationDelay: '0.9s' }}
      >
        ✦
      </span>
      <span
        className="animate-tg-twinkle absolute top-6 right-1/3 text-sm font-bold text-orange-primary"
        style={{ animationDelay: '1.5s' }}
      >
        ✧
      </span>
    </div>
  )
}

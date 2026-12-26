import type { CSSProperties } from 'react'
import { useCelebration } from '../../context/CelebrationContext'
import { BurgerGenieMascot } from '../illustrations/BurgerGenieMascot'

const CART_STARS = [
  { left: '18%', tx: '-26px', ty: '-18px', color: '#F6AE2D', size: '16px', char: '★' },
  { left: '30%', tx: '-14px', ty: '-26px', color: '#F26419', size: '13px', char: '✦' },
  { left: '50%', tx: '0px', ty: '-28px', color: '#FFD43B', size: '18px', char: '★' },
  { left: '70%', tx: '14px', ty: '-24px', color: '#F26419', size: '13px', char: '✦' },
  { left: '82%', tx: '26px', ty: '-16px', color: '#F6AE2D', size: '16px', char: '★' },
]

const ORDER_PETALS = [
  { left: '10%', drift: '28px', spin: '240deg', delay: '0ms', dur: '2700ms', color: '#FF8A65', isStar: false },
  { left: '20%', drift: '-22px', spin: '310deg', delay: '180ms', dur: '2900ms', color: '#F6AE2D', isStar: true },
  { left: '31%', drift: '35px', spin: '200deg', delay: '80ms', dur: '2600ms', color: '#F48FB1', isStar: false },
  { left: '42%', drift: '-18px', spin: '270deg', delay: '260ms', dur: '3100ms', color: '#FFD43B', isStar: true },
  { left: '54%', drift: '26px', spin: '340deg', delay: '120ms', dur: '2800ms', color: '#FFAB91', isStar: false },
  { left: '66%', drift: '-30px', spin: '220deg', delay: '320ms', dur: '3000ms', color: '#F6AE2D', isStar: true },
  { left: '77%', drift: '20px', spin: '290deg', delay: '60ms', dur: '2700ms', color: '#F48FB1', isStar: false },
  { left: '88%', drift: '-25px', spin: '260deg', delay: '220ms', dur: '2900ms', color: '#F26419', isStar: false },
]

const FIREWORK_BURSTS = [
  { left: '22%', top: '64px', delay: '0ms', color: '#F6AE2D' },
  { left: '50%', top: '52px', delay: '240ms', color: '#F26419' },
  { left: '78%', top: '68px', delay: '140ms', color: '#FFD43B' },
]

const ANGLES = [0, 45, 90, 135, 180, 225, 270, 315]

/**
 * Mobile-first, non-blocking top celebration layer.
 * Uses pointer-events: none, respects CSS safe-area insets and prefers-reduced-motion.
 */
export function CelebrationOverlay() {
  const { active } = useCelebration()

  if (!active) return null

  const isOrder = active.type === 'order_placed'
  const isDelivered = active.type === 'order_delivered'

  return (
    <div
      key={active.id}
      className="pointer-events-none fixed inset-x-0 top-0 z-50 overflow-hidden"
      style={{ paddingTop: 'env(safe-area-inset-top, 0px)', height: '300px' }}
      aria-live="polite"
      role="status"
    >
      {/* Decorative particle effects */}
      {active.type === 'cart' && (
        <div className="relative h-20 w-full">
          {CART_STARS.map((s, idx) => (
            <span
              key={idx}
              style={
                {
                  left: s.left,
                  top: '38px',
                  color: s.color,
                  fontSize: s.size,
                  '--tx': s.tx,
                  '--ty': s.ty,
                } as CSSProperties
              }
              className="animate-tg-star-pop absolute font-bold drop-shadow-xs"
              aria-hidden="true"
            >
              {s.char}
            </span>
          ))}
        </div>
      )}

      {isOrder && (
        <div className="relative h-64 w-full">
          {ORDER_PETALS.map((p, idx) => (
            <span
              key={idx}
              style={
                {
                  left: p.left,
                  top: '0px',
                  '--drift': p.drift,
                  '--spin': p.spin,
                  '--fall-delay': p.delay,
                  '--fall-duration': p.dur,
                  backgroundColor: p.isStar ? 'transparent' : p.color,
                  color: p.color,
                } as CSSProperties
              }
              className={`animate-tg-petal-fall absolute ${
                p.isStar ? 'text-base font-bold' : 'h-3 w-4 rounded-tl-full rounded-br-full opacity-90'
              }`}
              aria-hidden="true"
            >
              {p.isStar ? '★' : ''}
            </span>
          ))}
        </div>
      )}

      {isDelivered && (
        <div className="relative h-56 w-full">
          {FIREWORK_BURSTS.map((fw, bIdx) => (
            <div
              key={bIdx}
              style={{ left: fw.left, top: fw.top }}
              className="absolute"
              aria-hidden="true"
            >
              {ANGLES.map((angle) => (
                <span
                  key={angle}
                  style={
                    {
                      backgroundColor: fw.color,
                      '--angle': `${angle}deg`,
                      '--fw-delay': fw.delay,
                    } as CSSProperties
                  }
                  className="animate-tg-firework-ray absolute h-3.5 w-1 rounded-full"
                />
              ))}
              <span
                style={{ color: '#F6AE2D', '--tx': '0px', '--ty': '-10px' } as CSSProperties}
                className="animate-tg-star-pop absolute -translate-x-1/2 -translate-y-1/2 text-lg"
              >
                ★
              </span>
            </div>
          ))}
        </div>
      )}

      {/* Top Centered Celebration Toast */}
      <div
        style={{ '--toast-duration': `${active.durationMs}ms` } as CSSProperties}
        className="tg-celebration-top animate-tg-toast fixed left-1/2 flex w-[calc(100%-2rem)] max-w-sm items-center gap-3 rounded-2xl border border-amber-200 bg-surface/98 px-4 py-3 shadow-xl backdrop-blur-xs"
      >
        {(isOrder || isDelivered) ? (
          <BurgerGenieMascot mood="celebrate" size={44} className="shrink-0" />
        ) : (
          <span
            className="flex h-10 w-10 shrink-0 items-center justify-center rounded-xl bg-orange-soft text-xl"
            aria-hidden="true"
          >
            ✨
          </span>
        )}
        <div className="min-w-0 flex-1">
          <p className="font-display text-sm font-extrabold text-charcoal">
            {active.message}
          </p>
          {active.subMessage && (
            <p className="truncate text-xs font-medium text-muted">
              {active.subMessage}
            </p>
          )}
        </div>
      </div>
    </div>
  )
}

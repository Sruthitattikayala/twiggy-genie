interface DeliveryScooterIllustrationProps {
  size?: number
  className?: string
}

/**
 * Custom 3D chibi courier riding an orange Twiggy Genie delivery scooter.
 */
export function DeliveryScooterIllustration({
  size = 112,
  className = '',
}: DeliveryScooterIllustrationProps) {
  return (
    <img
      src="/images/delivery-scooter.jpg"
      alt="Cute courier riding an orange delivery scooter"
      width={size}
      height={size}
      draggable={false}
      style={{ width: size, height: Math.round(size * 0.92) }}
      className={`shrink-0 select-none object-contain mix-blend-multiply ${className}`}
    />
  )
}

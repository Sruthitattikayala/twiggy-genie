interface PiggyBankIllustrationProps {
  size?: number
  className?: string
}

/**
 * Custom 3D peach-orange piggy bank with golden rupee coins for the Budget Guardian.
 */
export function PiggyBankIllustration({
  size = 84,
  className = '',
}: PiggyBankIllustrationProps) {
  return (
    <img
      src="/images/piggy-bank.jpg"
      alt="Cute piggy bank protecting golden rupee coins"
      width={size}
      height={size}
      draggable={false}
      style={{ width: size, height: size }}
      className={`shrink-0 select-none object-contain mix-blend-multiply ${className}`}
    />
  )
}

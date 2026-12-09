// Marca do Repique: o "R" com o ponto. O nome e o logo do openGym não fazem parte desta distribuição.
const LIME = '#C6F25A'

function Mark({ className, style, width, height, color = LIME }) {
  return (
    <svg className={className} viewBox="26 18 62 68" width={width} height={height} fill="none"
      aria-hidden="true" focusable="false" style={style}>
      <path d="M38,75 V34 H55 A11.5,11.5 0 0 1 55,57 H38" stroke={color} strokeWidth="10" strokeLinecap="round" strokeLinejoin="round" />
      <path d="M52,58 L67,75" stroke={color} strokeWidth="10" strokeLinecap="round" />
      <circle cx="76" cy="31" r="5.5" fill="currentColor" />
    </svg>
  )
}

export function BrandMark({ height = 24, color = LIME, className, style }) {
  return <Mark className={className} width={height * 62 / 68} height={height} color={color} style={{ flex: 'none', ...style }} />
}

export default function BrandLogo({ size = 34, as: Tag = 'span', className = '', style }) {
  return (
    <Tag className={('brand-lockup ' + className).trim()} dir="ltr" style={{ fontSize: size, ...style }}>
      <Mark className="brand-lockup-mark brand-lockup-open" style={{ width: 'calc(1.07em * 62 / 68)', fill: 'none' }} />
      <span className="brand-lockup-open">Repique</span>
    </Tag>
  )
}

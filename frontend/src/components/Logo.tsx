export default function Logo({ size = 24 }: { size?: number }) {
  return (
    <svg width={size} height={size} viewBox="0 0 32 32" className="me-2" aria-hidden="true">
      <path d="M8 23 16 8l8 15z" fill="none" stroke="var(--tblr-primary)" strokeWidth="2" />
      <g fill="var(--tblr-primary)"><circle cx="16" cy="8" r="4" /><circle cx="8" cy="23" r="4" /><circle cx="24" cy="23" r="4" /></g>
    </svg>
  )
}

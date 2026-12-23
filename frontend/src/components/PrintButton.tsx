import { IconPrinter } from '@tabler/icons-react'

export default function PrintButton({ label = 'Stampa' }: { label?: string }) {
  return (
    <button type="button" className="btn btn-outline-secondary btn-sm no-print" onClick={() => window.print()}>
      <IconPrinter size={16} className="me-1" />{label}
    </button>
  )
}

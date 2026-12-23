const rupees = new Intl.NumberFormat('en-IN', { style: 'currency', currency: 'INR' })

/** 125000 -> "₹1,25,000.00" (Indian digit grouping: lakhs and crores). */
export function formatRupees(amount) {
  return rupees.format(amount)
}

/**
 * GST rates offered in the item form, in percent.
 * Since the September 2025 reform most goods and services are 5% or 18%, 40% applies to
 * luxury and "sin" goods, and 0.25% / 3% are special rates (rough diamonds, gold).
 * The database accepts any rate from 0 to 100, so this list can change without a migration.
 */
export const GST_RATES = ['0', '0.25', '3', '5', '18', '40']

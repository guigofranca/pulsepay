import type { TransactionType } from "./types";

export function formatMoney(value: string | number, currency = "USD"): string {
  const amount = typeof value === "string" ? Number(value) : value;
  return new Intl.NumberFormat("en-US", {
    style: "currency",
    currency,
  }).format(Number.isFinite(amount) ? amount : 0);
}

export function formatDate(iso: string): string {
  return new Date(iso).toLocaleString("en-US", {
    dateStyle: "medium",
    timeStyle: "short",
  });
}

/** Signed direction for a transaction relative to the current account. */
export function isCredit(type: TransactionType): boolean {
  return type === "DEPOSIT" || type === "TRANSFER_IN";
}

export function transactionLabel(type: TransactionType): string {
  switch (type) {
    case "DEPOSIT":
      return "Deposit";
    case "WITHDRAWAL":
      return "Withdrawal";
    case "TRANSFER_IN":
      return "Received";
    case "TRANSFER_OUT":
      return "Sent";
    default:
      return type;
  }
}

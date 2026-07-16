"use client";

import { useEffect, useState, type FormEvent } from "react";
import { useRouter } from "next/navigation";
import {
  AccountApi,
  TransactionApi,
  errorMessage,
  newIdempotencyKey,
} from "@/lib/api";
import { formatMoney } from "@/lib/format";
import type { AccountResponse } from "@/lib/types";
import { RequireAuth } from "@/components/RequireAuth";
import { Alert, Button, Card, Field, Success } from "@/components/ui";

function TransferContent() {
  const router = useRouter();
  const [account, setAccount] = useState<AccountResponse | null>(null);
  const [recipient, setRecipient] = useState("");
  const [amount, setAmount] = useState("");
  const [description, setDescription] = useState("");
  const [error, setError] = useState("");
  const [success, setSuccess] = useState("");
  const [submitting, setSubmitting] = useState(false);
  // Stable key for the current transfer intent, so a retry after a network
  // hiccup is not processed twice by the API.
  const [idempotencyKey, setIdempotencyKey] = useState(newIdempotencyKey());

  useEffect(() => {
    AccountApi.me()
      .then(setAccount)
      .catch(() => undefined);
  }, []);

  async function onSubmit(e: FormEvent) {
    e.preventDefault();
    setError("");
    setSuccess("");
    setSubmitting(true);
    try {
      await TransactionApi.transfer(
        {
          recipientAccountNumber: recipient.trim(),
          amount,
          description: description || undefined,
        },
        idempotencyKey,
      );
      setSuccess(
        `Sent ${formatMoney(amount, account?.currency ?? "USD")} to ${recipient.trim()}.`,
      );
      setRecipient("");
      setAmount("");
      setDescription("");
      setIdempotencyKey(newIdempotencyKey());
      setTimeout(() => router.push("/transactions"), 900);
    } catch (err) {
      setError(errorMessage(err));
    } finally {
      setSubmitting(false);
    }
  }

  return (
    <div className="mx-auto max-w-lg space-y-6">
      <div>
        <h1 className="text-2xl font-bold text-slate-900">Send money</h1>
        <p className="text-sm text-slate-500">
          Transfer funds to another PulsePay account.
        </p>
      </div>

      <Card>
        <div className="mb-4 flex items-center justify-between rounded-lg bg-slate-50 px-4 py-3 text-sm">
          <span className="text-slate-500">Your balance</span>
          <span className="font-semibold text-slate-900">
            {account ? formatMoney(account.balance, account.currency) : "—"}
          </span>
        </div>
        <form onSubmit={onSubmit} className="space-y-4">
          <Alert message={error} />
          <Success message={success} />
          <Field
            label="Recipient account number"
            name="recipient"
            type="text"
            required
            placeholder="PP0123456789"
            value={recipient}
            onChange={(e) => setRecipient(e.target.value)}
          />
          <Field
            label="Amount"
            name="amount"
            type="number"
            step="0.01"
            min="0.01"
            required
            placeholder="0.00"
            value={amount}
            onChange={(e) => setAmount(e.target.value)}
          />
          <Field
            label="Note (optional)"
            name="description"
            type="text"
            maxLength={255}
            placeholder="What's it for?"
            value={description}
            onChange={(e) => setDescription(e.target.value)}
          />
          <Button type="submit" loading={submitting} className="w-full">
            Send money
          </Button>
        </form>
      </Card>
    </div>
  );
}

export default function TransferPage() {
  return (
    <RequireAuth>
      <TransferContent />
    </RequireAuth>
  );
}
